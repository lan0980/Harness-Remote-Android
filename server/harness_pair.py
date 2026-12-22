#!/usr/bin/env python3
"""Harness Remote restricted SSH pairing. Install only as a dedicated non-root account."""
import argparse,base64,contextlib,datetime,fcntl,getpass,hashlib,json,os,pathlib,pwd,re,shlex,shutil,socket,stat,subprocess,sys,tempfile,threading,time,uuid
from urllib.parse import urlparse,parse_qs
TTL=300
ID=re.compile(r"[a-f0-9]{32}\Z")
HOST=re.compile(r"[A-Za-z0-9](?:[A-Za-z0-9.-]{0,251}[A-Za-z0-9])?\Z")
PIN=re.compile(r"SHA256:[A-Za-z0-9+/]{43}\Z")
TAG="harness-remote:"
def port(x):
 x=int(x)
 if not 1<=x<=65535:raise ValueError("invalid port")
 return x
def command_kind(role,original):
 if role=="bootstrap" and original=="harness-pair":return "activate"
 if role=="device" and original=="harness-proxy":return "proxy"
 if role=="device" and original=="harness-token":return "token"
 raise ValueError("command denied")
def safe_dir(p):
 if p.is_symlink():raise ValueError("symlink not supported")
 p.mkdir(mode=0o700,parents=True,exist_ok=True)
 if not p.is_dir() or p.stat().st_uid!=os.getuid() or p.stat().st_mode&0o022:raise ValueError("unsafe directory")
def norm_pub(s):
 if len(s)>4096 or "\r" in s or "\n" in s.strip():raise ValueError("invalid public key")
 a=s.strip().split()
 if len(a)<2 or a[0]!="ssh-rsa":raise ValueError("RSA public key required")
 try:base64.b64decode(a[1],validate=True)
 except Exception:raise ValueError("invalid key")
 with tempfile.TemporaryDirectory() as d:
  p=pathlib.Path(d)/"pub";p.write_text(" ".join(a[:2])+"\n")
  r=subprocess.run(["ssh-keygen","-lf",str(p),"-E","sha256"],capture_output=True,text=True)
  if r.returncode or int(r.stdout.split()[0])<2048:raise ValueError("RSA >=2048 required")
 return " ".join(a[:2])
def b64(x):return base64.urlsafe_b64encode(x).decode().rstrip("=")
def validate_cfg(c):
 if not HOST.fullmatch(c["host"]) or ".." in c["host"] or not re.fullmatch(r"[A-Za-z0-9_.-]{1,64}",c["user"]) or c["user"]=="root":raise ValueError("invalid dedicated host/user")
 port(c["ssh_port"]);port(c["dsh_port"])
 if c["host_type"] not in ("ECDSA","RSA") or not PIN.fullmatch(c["pin"]):raise ValueError("invalid host key")
class Manager:
 def __init__(self,home):
  self.home=pathlib.Path(home);self.base=self.home/".harness-remote";self.records=self.base/"devices";self.ssh=self.home/".ssh";self.auth=self.ssh/"authorized_keys";self.config=self.base/"config.json";self.token=self.base/"token";self.helper=self.base/"harness_pair.py"
 def prepare(self):
  for p in (self.base,self.records,self.ssh):safe_dir(p)
  if self.auth.is_symlink():raise ValueError("unsafe authorized_keys")
  if self.auth.exists() and (not self.auth.is_file() or self.auth.stat().st_uid!=os.getuid() or self.auth.stat().st_mode&0o022):raise ValueError("unsafe authorized_keys")
  if not self.auth.exists():
   fd=os.open(self.auth,os.O_CREAT|os.O_EXCL|os.O_WRONLY|os.O_NOFOLLOW,0o600);os.close(fd)
 def write(self,p,data):
  fd,tmp=tempfile.mkstemp(dir=p.parent,prefix=".new-")
  try:
   with os.fdopen(fd,"w") as f:json.dump(data,f);f.flush();os.fsync(f.fileno())
   os.replace(tmp,p)
  finally:
   if os.path.exists(tmp):os.unlink(tmp)
 def read(self,p):return json.loads(p.read_text())
 def record(self,id):
  if not ID.fullmatch(id):raise ValueError("invalid id")
  return self.records/(id+".json")
 @contextlib.contextmanager
 def lock(self):
  with open(self.base/"lock","a") as f:fcntl.flock(f,fcntl.LOCK_EX);yield
 def append(self,line):
  fd=os.open(self.auth,os.O_RDWR|os.O_APPEND|os.O_NOFOLLOW)
  with os.fdopen(fd,"a+b") as f:
   f.seek(0,os.SEEK_END);n=f.tell();last=b""
   if n:f.seek(-1,os.SEEK_END);last=f.read(1)
   f.write((b"\n" if n and last!=b"\n" else b"")+line.encode()+b"\n");f.flush();os.fsync(f.fileno())
 def forced(self,role,id):
  # Restrict path characters and quote explicitly for the login shell.
  v=str(self.helper)
  if not re.fullmatch(r"[/A-Za-z0-9_.-]+",v):raise ValueError("unsupported account path")
  return 'command="'+shlex.quote(sys.executable)+' '+shlex.quote(v)+' forced '+role+' '+id+'"'
 def issue(self,c,now=None):
  validate_cfg(c);now=int(time.time() if now is None else now);expires=now+TTL;id=uuid.uuid4().hex
  with tempfile.TemporaryDirectory() as d:
   p=pathlib.Path(d)/"key";subprocess.run(["ssh-keygen","-q","-t","rsa","-b","3072","-m","PEM","-N","","-f",str(p)],check=True)
   key=p.read_bytes();pub=norm_pub(p.with_suffix(".pub").read_text())
   expiry=datetime.datetime.fromtimestamp(expires,datetime.timezone.utc).strftime("%Y%m%d%H%M%SZ")
   with self.lock():
    self.write(self.record(id),dict(state="issued",expires=expires,port=port(c["dsh_port"])))
    self.append('restrict,expiry-time="'+expiry+'",'+self.forced("bootstrap",id)+" "+pub+" "+TAG+id+":bootstrap")
   values=[c["host"],str(c["ssh_port"]),c["user"],c["host_type"],c["pin"],str(c["dsh_port"]),id,str(expires),b64(key)]
   return id,"HR1."+b64("\n".join(values).encode())
 def activate(self,id,pub,now=None):
  pub=norm_pub(pub);now=int(time.time() if now is None else now)
  with self.lock():
   p=self.record(id);r=self.read(p)
   if r["state"]!="issued" or now>=r["expires"]:raise ValueError("expired or consumed")
   # Consume before append (crash fails closed); no arbitrary shell/forwarding.
   if any(pub.split()[1] in x.split() for x in self.auth.read_text().splitlines()):raise ValueError("device key already exists")
   r["state"]="active";r["device_hash"]=hashlib.sha256(pub.encode()).hexdigest()
   self.write(p,r);self.append("restrict,"+self.forced("device",id)+" "+pub+" "+TAG+id+":device")
 def active(self,id):
  try:return self.read(self.record(id))["state"]=="active"
  except (OSError,ValueError,KeyError):return False
 def revoke(self,id):
  with self.lock():
   p=self.record(id);r=self.read(p);r["state"]="revoked";self.write(p,r)
   # Keep all other lines byte-for-byte; only remove entries carrying exact own tag.
   orig=self.auth.read_bytes();tags={(TAG+id+":device").encode(),(TAG+id+":bootstrap").encode()}
   parts=orig.splitlines(keepends=True);out=b"".join(l for l in parts if not (l.strip().split() and l.strip().split()[-1] in tags))
   fd,tmp=tempfile.mkstemp(dir=self.ssh,prefix=".harness-auth-")
   try:
    with os.fdopen(fd,"wb") as f:f.write(out);f.flush();os.fsync(f.fileno())
    if self.auth.read_bytes()!=orig:raise ValueError("authorized_keys changed concurrently; re-run revoke")
    os.replace(tmp,self.auth)
   finally:
    if os.path.exists(tmp):os.unlink(tmp)
 def fetch_token(self,id):
  if not self.active(id):raise ValueError("device revoked")
  return self.token.read_text().strip() if self.token.exists() else ""
 @contextlib.contextmanager
 def proxy_slot(self,id):
  if not ID.fullmatch(id):raise ValueError("invalid id")
  for n in range(8):
   fd=os.open(self.records/(id+".slot."+str(n)),os.O_CREAT|os.O_RDWR|os.O_NOFOLLOW,0o600)
   try:
    try:fcntl.flock(fd,fcntl.LOCK_EX|fcntl.LOCK_NB)
    except BlockingIOError:continue
    yield
    return
   finally:os.close(fd)
  raise ValueError("device connection limit")
 def fixed_proxy(self,id):
  with self.proxy_slot(id):self._fixed_proxy(id)
 def _fixed_proxy(self,id):
  if not self.active(id):raise ValueError("device revoked")
  target=self.read(self.record(id))["port"]
  stop=threading.Event()
  with socket.create_connection(("127.0.0.1",port(target)),timeout=8) as sock:
   sock.settimeout(5)
   def incoming():
    try:
     while not stop.is_set() and self.active(id):
      data=os.read(0,32768)
      if not data:break
      if not self.active(id):break
      sock.sendall(data)
     try:sock.shutdown(socket.SHUT_WR)
     except OSError:pass
    except OSError:stop.set()
   threading.Thread(target=incoming,daemon=True).start()
   try:
    while not stop.is_set() and self.active(id):
     try:data=sock.recv(32768)
     except socket.timeout:continue
     if not data:break
     if not self.active(id):break
     view=memoryview(data)
     while view:view=view[os.write(1,view):]
   finally:
    stop.set()
    try:sock.shutdown(socket.SHUT_RDWR)
    except OSError:pass
def check_loopback(p):
 r=subprocess.run(["ss","-H","-ltn","sport","=",":"+str(p)],capture_output=True,text=True,check=True)
 addresses=[x.split()[3] for x in r.stdout.splitlines() if len(x.split())>=5]
 if not addresses or "127.0.0.1:"+str(p) not in addresses or any(x not in ("127.0.0.1:"+str(p),"[::1]:"+str(p)) for x in addresses):raise ValueError("Harness is not exclusively loopback; stop and inspect")
def save_token(m,value):
 value=value.strip()
 if value.startswith(("http://","https://")):value=parse_qs(urlparse(value).query).get("token",[""])[0]
 if not value or len(value)>4096 or any(ord(x)<33 or ord(x)>126 for x in value):raise ValueError("invalid token")
 fd,tmp=tempfile.mkstemp(dir=m.base,prefix=".token-")
 with os.fdopen(fd,"w") as f:f.write(value);f.flush();os.fsync(f.fileno())
 os.replace(tmp,m.token)
def main():
 if os.geteuid()==0:raise ValueError("Do not run as root; use dedicated SSH account")
 os.umask(0o077)
 p=argparse.ArgumentParser();sub=p.add_subparsers(dest="mode",required=True)
 i=sub.add_parser("install");i.add_argument("--host",required=True);i.add_argument("--ssh-port",type=int,default=22);i.add_argument("--dsh-port",type=int,default=3080);i.add_argument("--key-type",choices=["ECDSA","RSA"],default="ECDSA")
 sub.add_parser("issue");sub.add_parser("set-token");sub.add_parser("list")
 q=sub.add_parser("revoke");q.add_argument("id")
 f=sub.add_parser("forced");f.add_argument("role",choices=["bootstrap","device"]);f.add_argument("id")
 a=p.parse_args();m=Manager(pathlib.Path.home());m.prepare()
 if a.mode=="install":
  check_loopback(a.dsh_port)
  key="/etc/ssh/ssh_host_"+a.key_type.lower()+"_key.pub"
  out=subprocess.check_output(["ssh-keygen","-lf",key,"-E","sha256"],text=True).split()
  c=dict(host=a.host,user=pwd.getpwuid(os.getuid()).pw_name,ssh_port=a.ssh_port,dsh_port=a.dsh_port,host_type=a.key_type,pin=out[1]);validate_cfg(c)
  if m.config.exists():raise ValueError("Already installed; do not overwrite configured endpoint")
  if pathlib.Path(__file__).resolve()!=m.helper.resolve():shutil.copyfile(__file__,m.helper);m.helper.chmod(0o700)
  m.write(m.config,c);print("Installed. Now run set-token in this trusted terminal.")
 elif a.mode=="set-token":m.read(m.config);save_token(m,getpass.getpass("Harness current startup URL/token (hidden): "));print("Saved privately.")
 elif a.mode=="issue":
  c=m.read(m.config);check_loopback(c["dsh_port"]);
  if not m.token.exists() or not m.token.read_text().strip():raise ValueError("Set current Harness token first")
  id,code=m.issue(c);print("Pair ID:",id,file=sys.stderr);print(code)
 elif a.mode=="list":
  for p in sorted(m.records.glob("*.json")):
   r=m.read(p);print(p.stem,r["state"],"expires",r["expires"])
 elif a.mode=="revoke":m.revoke(a.id);print("Revoked; previous sessions stop on next auth check.")
 else:
  kind=command_kind(a.role,os.environ.get("SSH_ORIGINAL_COMMAND",""))
  if kind=="activate":m.activate(a.id,sys.stdin.readline(4097));print("OK")
  elif kind=="token":print("TOKEN "+b64(m.fetch_token(a.id).encode()))
  else:m.fixed_proxy(a.id)
if __name__=="__main__":
 try:main()
 except Exception as e:
  # Forced channels never expose internal paths, token, key or exception details.
  if "forced" in sys.argv:print("DENIED",file=sys.stderr)
  else:print("Error:",str(e),file=sys.stderr)
  sys.exit(1)
