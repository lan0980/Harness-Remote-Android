"""Actual SSH wire protocol + real forced helper; Paramiko implements authorization policy in fixture, not OpenSSH sshd."""
import os,sys,pathlib,tempfile,socket,threading,subprocess,base64,hashlib,http.server,shutil,time
import paramiko
root=pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0,str(root/"server"));import harness_pair as h
hostkey=paramiko.RSAKey.generate(2048)
rotated=False
class Handler(http.server.BaseHTTPRequestHandler):
 def do_GET(self):
  if rotated and self.headers.get("Cookie")!="sid=new":self.send_response(401);self.send_header("Content-Length","0");self.end_headers();return
  b=b"paired-fixed-proxy";self.send_response(200);self.send_header("Content-Length",str(len(b)));self.end_headers();self.wfile.write(b)
 def log_message(self,*a):pass
http=http.server.ThreadingHTTPServer(("127.0.0.1",0),Handler);threading.Thread(target=http.serve_forever,daemon=True).start()
with tempfile.TemporaryDirectory() as d:
 home=pathlib.Path(d);m=h.Manager(home);m.prepare();shutil.copyfile(root/"server"/"harness_pair.py",m.helper);h.save_token(m,pathlib.Path(os.environ["DSH_TOKEN_FILE"]).read_text() if os.environ.get("DSH_TOKEN_FILE") else "synthetic-token")
 ls=socket.socket();ls.bind(("127.0.0.1",0));ls.listen(8)
 cfg=dict(host="127.0.0.1",ssh_port=ls.getsockname()[1],user="fixture",host_type="RSA",pin="SHA256:"+base64.b64encode(hashlib.sha256(hostkey.asbytes()).digest()).decode().rstrip("="),dsh_port=int(os.environ.get("DSH_PORT",http.server_port)))
 id,code=m.issue(cfg);(home/"code").write_text(code);key=home/"device"
 subprocess.run(["ssh-keygen","-q","-t","rsa","-b","2048","-m","PEM","-N","","-f",str(key)],check=True)
 class Server(paramiko.ServerInterface):
  def __init__(self):self.role=None
  def check_auth_publickey(self,user,k):
   for l in m.auth.read_text().splitlines():
    f=l.split()
    if user=="fixture" and k.get_base64() in f and f[-1] in (h.TAG+id+":bootstrap",h.TAG+id+":device"):
     self.role=f[-1].split(":")[-1];return paramiko.AUTH_SUCCESSFUL
   return paramiko.AUTH_FAILED
  def get_allowed_auths(self,user):return "publickey"
  def check_channel_request(self,kind,chanid):return paramiko.OPEN_SUCCEEDED if kind=="session" else paramiko.OPEN_FAILED_ADMINISTRATIVELY_PROHIBITED
  def check_channel_direct_tcpip_request(self,*a):return paramiko.OPEN_FAILED_ADMINISTRATIVELY_PROHIBITED
  def check_channel_exec_request(self,ch,cmd):
   def work():
    env=dict(os.environ,HOME=str(home),SSH_ORIGINAL_COMMAND=cmd.decode())
    proc=subprocess.Popen([sys.executable,str(m.helper),"forced",self.role,id],stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,env=env)
    def feed():
     try:
      while True:
       b=ch.recv(32768)
       if not b:break
       proc.stdin.write(b);proc.stdin.flush()
     except Exception:pass
     finally:
      try:proc.stdin.close()
      except Exception:pass
    threading.Thread(target=feed,daemon=True).start()
    try:
     while True:
      b=os.read(proc.stdout.fileno(),32768)
      if not b:break
      ch.sendall(b)
     ch.send_exit_status(proc.wait(timeout=5))
    except Exception:proc.kill()
    finally:ch.close()
   threading.Thread(target=work,daemon=True).start();return True
 def serve(s):
  t=paramiko.Transport(s);t.add_server_key(hostkey)
  try:
   t.start_server(server=Server())
   while t.is_active():
    c=t.accept(1)
    if c:pass
  except Exception:pass
  finally:t.close()
 def accept():
  while True:
   try:s,_=ls.accept()
   except OSError:return
   threading.Thread(target=serve,args=(s,),daemon=True).start()
 threading.Thread(target=accept,daemon=True).start()
 cp=["java","-cp",str(root/"build/core")+":"+str(root/"tooling/jsch.jar")]
 args=cp+["com.harnessremote.client.PairIntegration",str(home/"code"),str(key)]
 if os.environ.get("DSH_TOKEN_FILE"):args.append(os.environ["DSH_TOKEN_FILE"])
 subprocess.run(args,check=True,timeout=55)
 if not os.environ.get("DSH_TOKEN_FILE"):
  h.save_token(m,"synthetic-token-rotated");rotated=True
  subprocess.run(cp+["com.harnessremote.client.PairRecoveryTest",str(home/"code"),str(key)],check=True,timeout=30)
 m.revoke(id)
 subprocess.run(cp+["com.harnessremote.client.PairRevokedTest",str(home/"code"),str(key)],check=True,timeout=30)
 ls.close()
