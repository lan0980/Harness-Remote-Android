#!/bin/bash
# Harness Remote automatic launch-token sync, release 0.5.0
# Install only for an existing dsh-web / harnessremote installation.
set -euo pipefail
umask 077
if [ "$(id -u)" != 0 ]; then
    echo '请以 sudo bash 运行本脚本。' >&2; exit 1
fi
if [ "$#" -gt 1 ] || { [ "$#" = 1 ] && [ "$1" != "--uninstall" ]; }; then
    echo '用法：sudo bash HarnessRemote-AutoSync-0.5.0.sh [--uninstall]' >&2; exit 1
fi
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
cat > "$tmp/harnessremote-token-sync.py" <<'HARNESS_REMOTE_STATIC_FILE_EOF'
#!/usr/bin/python3
"""Copy only the current dsh-web loopback launch token to the existing pairing helper."""
import hashlib
import json
import os
import pathlib
import pwd
import re
import stat
import subprocess
import sys
import tempfile
from urllib.parse import parse_qs

UNIT = 'dsh-web.service'
ACCOUNT = 'harnessremote'
HOME = pathlib.Path('/home/harnessremote')
BASE = HOME / '.harness-remote'
HELPER = BASE / 'harness_pair.py'
TOKEN_FILE = BASE / 'token'
CACHE = pathlib.Path('/run/harnessremote-token-sync/current.json')
UPDATED = 'updated'
UNCHANGED = 'unchanged'
DEFERRED = 'deferred'
FAILED = 'failed'
INVOCATION = re.compile(r'[0-9a-f]{32}')
URL_TOKEN = re.compile(r'(?<!\S)https?://(?:127\.0\.0\.1|localhost):3080/\?token=([A-Za-z0-9._~%+\-]{1,4096})(?=$|[\s\x1b])')
BIN = '/usr/bin/'

def extract_token(log):
    """Return one unambiguous token only; never accept a remote URL."""
    log = re.sub(r'\x1b\[[0-?]*[ -/]*[@-~]', '', log)
    raw_values = URL_TOKEN.findall(log)
    values = set()
    for raw in raw_values:
        vals = parse_qs('token=' + raw, strict_parsing=True).get('token', [])
        if len(vals) != 1 or not re.fullmatch(r'[!-~]{1,4096}', vals[0]):
            return None
        values.add(vals[0])
    return next(iter(values)) if len(values) == 1 else None

def parse_snapshot(output):
    fields = dict(line.split('=', 1) for line in output.splitlines() if '=' in line)
    inv = fields.get('InvocationID', '').lower()
    pid = fields.get('MainPID', '')
    if fields.get('ActiveState') != 'active' or not INVOCATION.fullmatch(inv) or not pid.isdecimal() or int(pid) <= 0 or inv == '0' * 32:
        return None
    return inv, int(pid)

def cache_record(snapshot, token):
    return {'invocation': snapshot[0], 'pid': snapshot[1], 'sha256': hashlib.sha256(token.encode()).hexdigest()}

def synchronize(snapshot, read_journal, read_old, write_new, cached, put_cache):
    before = snapshot()
    if before is None:
        return DEFERRED
    old = read_old()
    if old and cached == cache_record(before, old):
        return UNCHANGED
    token = extract_token(read_journal(before[0]))
    if token is None or snapshot() != before:
        return DEFERRED
    if token == old:
        put_cache(cache_record(before, token))
        return UNCHANGED
    if not write_new(token):
        return FAILED
    # A restart during the helper write can leave stale credentials briefly;
    # do not mark it as done, so the next timer run picks the latest invocation.
    if snapshot() != before:
        return DEFERRED
    put_cache(cache_record(before, token))
    return UPDATED

def command(args, timeout=5):
    return subprocess.check_output(args, text=True, errors='replace', stderr=subprocess.DEVNULL, timeout=timeout)

def current_snapshot():
    return parse_snapshot(command([BIN+'systemctl', 'show', UNIT, '-p', 'ActiveState', '-p', 'MainPID', '-p', 'InvocationID']))

def current_journal(inv):
    # Scope to the precise current unit invocation, not older startup tokens.
    # Limit the number of records; auto-sync checks promptly after a restart.
    return command([BIN+'journalctl', '-u', UNIT, '_SYSTEMD_INVOCATION_ID='+inv, '-n', '1000', '-o', 'cat', '--no-pager', '--quiet'], timeout=8)

def read_old(uid):
    try:
        fd = os.open(TOKEN_FILE, os.O_RDONLY | os.O_NOFOLLOW | os.O_NONBLOCK)
    except FileNotFoundError:
        return None
    try:
        st = os.fstat(fd)
        if not stat.S_ISREG(st.st_mode) or st.st_uid != uid or st.st_mode & 0o077:
            raise RuntimeError('unsafe token file')
        data = os.read(fd, 4097)
        if len(data) > 4096:
            raise RuntimeError('invalid token size')
        return data.decode().strip()
    finally:
        os.close(fd)

def write_new(token, account):
    # The root service must never execute user-owned code as root. Drop
    # supplementary groups and all inherited environment before the helper.
    # getpass uses stdin because the child is detached; capture both streams
    # (including the warning) so credentials cannot enter the service log.
    proc = subprocess.run([BIN+'python3','-I',str(HELPER),'set-token'],
        input=token+'\n', text=True, capture_output=True, timeout=6,
        start_new_session=True, user=account.pw_uid, group=account.pw_gid,
        extra_groups=[], umask=0o077, cwd=str(HOME),
        env={'HOME':str(HOME), 'USER':ACCOUNT, 'LOGNAME':ACCOUNT,
             'PATH':'/usr/bin:/bin', 'LANG':'C.UTF-8'})
    return proc.returncode == 0 and 'Saved privately.' in proc.stdout

def read_cache():
    try:
        with CACHE.open('rb') as f:
            return json.loads(f.read(512))
    except (FileNotFoundError, ValueError):
        return None

def write_cache(value):
    # RuntimeDirectory is managed by systemd, root:root 0700.
    with tempfile.NamedTemporaryFile(mode='w', dir=CACHE.parent, delete=False) as f:
        tmp = pathlib.Path(f.name)
        json.dump(value, f)
    try:
        os.replace(tmp, CACHE)
    finally:
        tmp.unlink(missing_ok=True)

def main():
    if os.geteuid() != 0:
        print('Token sync must run as its isolated system service.', file=sys.stderr)
        return 1
    os.umask(0o077)
    try:
        account = pwd.getpwnam(ACCOUNT)
        if account.pw_uid == 0 or account.pw_dir != str(HOME):
            raise RuntimeError('invalid sync account')
        if not HELPER.is_file() or not (BASE/'config.json').is_file() or not (HOME/'.ssh'/'authorized_keys').is_file():
            raise RuntimeError('existing pairing installation missing')
        result = synchronize(current_snapshot, current_journal, lambda:read_old(account.pw_uid),
                             lambda t:write_new(t, account), read_cache(), write_cache)
        if result == UPDATED:
            print('Harness Remote token synchronized.')
        elif result == FAILED:
            print('Harness Remote token synchronization failed; will retry.', file=sys.stderr)
            return 1
        elif '--verbose' in sys.argv:
            print('Harness Remote sync '+result+'.')
        return 0
    except Exception:
        # Never print exception text or stack containing a journal/credential.
        print('Harness Remote token synchronization unavailable; will retry.', file=sys.stderr)
        return 1

if __name__ == '__main__':
    raise SystemExit(main())
HARNESS_REMOTE_STATIC_FILE_EOF
cat > "$tmp/harnessremote-token-sync.service" <<'HARNESS_REMOTE_STATIC_FILE_EOF'
[Unit]
Description=Harness Remote - sync current local DSH launch token
After=dsh-web.service

[Service]
Type=oneshot
ExecStart=/usr/bin/python3 -I /usr/local/libexec/harnessremote-token-sync.py
RuntimeDirectory=harnessremote-token-sync
RuntimeDirectoryMode=0700
RuntimeDirectoryPreserve=yes
UMask=0077
TimeoutStartSec=40s
Nice=10
TasksMax=16
MemoryMax=128M
NoNewPrivileges=yes
CapabilityBoundingSet=CAP_SETUID CAP_SETGID CAP_DAC_READ_SEARCH
PrivateTmp=yes
PrivateDevices=yes
ProtectSystem=strict
ProtectHome=read-only
ReadWritePaths=/home/harnessremote/.harness-remote
ProtectKernelTunables=yes
ProtectKernelModules=yes
ProtectControlGroups=yes
RestrictAddressFamilies=AF_UNIX
HARNESS_REMOTE_STATIC_FILE_EOF
cat > "$tmp/harnessremote-token-sync.timer" <<'HARNESS_REMOTE_STATIC_FILE_EOF'
[Unit]
Description=Harness Remote - automatic token recovery after restarts

[Timer]
OnBootSec=15s
OnUnitInactiveSec=15s
AccuracySec=2s
Unit=harnessremote-token-sync.service

[Install]
WantedBy=timers.target
HARNESS_REMOTE_STATIC_FILE_EOF

source_names=(harnessremote-token-sync.py harnessremote-token-sync.service harnessremote-token-sync.timer)
target_paths=(/usr/local/libexec/harnessremote-token-sync.py /etc/systemd/system/harnessremote-token-sync.service /etc/systemd/system/harnessremote-token-sync.timer)
# Refuse to overwrite or delete unrelated or locally modified files.
for i in "${!source_names[@]}"; do
    target="${target_paths[$i]}"
    if [ -e "$target" ] || [ -L "$target" ]; then
        if [ -L "$target" ] || [ ! -f "$target" ] || [ "$(stat -c '%u' "$target")" != 0 ] || ! cmp -s "$tmp/${source_names[$i]}" "$target"; then
            echo "检测到其他文件或本地修改，未覆盖：$target" >&2
            exit 1
        fi
    fi
done

if [ "${1:-}" = "--uninstall" ]; then
    if [ -f "${target_paths[2]}" ]; then
        systemctl disable --now harnessremote-token-sync.timer
    fi
    if [ -f "${target_paths[1]}" ]; then
        systemctl stop harnessremote-token-sync.service
    fi
    for target in "${target_paths[@]}"; do
        if [ -f "$target" ]; then rm -- "$target"; fi
    done
    systemctl daemon-reload
    echo '自动同步已卸载。原 DSH 服务、远舵配对和认证文件均未删除。'
    exit 0
fi

if [ "$(systemctl show -p LoadState --value dsh-web.service)" != loaded ]; then
    echo '未找到 dsh-web.service，未安装。' >&2; exit 1
fi
if ! getent passwd harnessremote >/dev/null || [ ! -f /home/harnessremote/.harness-remote/harness_pair.py ] || [ ! -f /home/harnessremote/.harness-remote/config.json ] || [ ! -f /home/harnessremote/.ssh/authorized_keys ]; then
    echo '未找到现有远舵配对工具，未安装。' >&2; exit 1
fi
for i in "${!source_names[@]}"; do
    install -D -o root -g root -m 0644 "$tmp/${source_names[$i]}" "${target_paths[$i]}"
done
systemd-analyze verify --man=no "${target_paths[1]}" "${target_paths[2]}"
systemctl daemon-reload
systemctl enable --now harnessremote-token-sync.timer >/dev/null
if systemctl start harnessremote-token-sync.service; then
    echo '自动同步服务首次执行结束。'
else
    echo '首次执行未成功，定时器将继续重试。' >&2
fi
echo "自动同步定时器状态：$(systemctl is-active harnessremote-token-sync.timer)"
echo "原 DSH 开机启动设置：$(systemctl is-enabled dsh-web.service || true)"
echo '已安装独立同步任务，不修改 dsh-web、不重启服务器、不开放端口。'
