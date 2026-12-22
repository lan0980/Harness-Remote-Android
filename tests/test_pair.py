import unittest,tempfile,sys,pathlib,json,subprocess,base64,time,socket,contextlib
from unittest.mock import patch
sys.path.insert(0,str(pathlib.Path(__file__).resolve().parents[1]/"server"))
import harness_pair as h
class PairTest(unittest.TestCase):
 def setUp(self):
  self.tmp=tempfile.TemporaryDirectory();self.home=pathlib.Path(self.tmp.name)
  self.m=h.Manager(self.home);self.m.prepare()
  self.cfg=dict(host="example.org",user="test",ssh_port=22,dsh_port=3080,host_type="RSA",pin="SHA256:"+"A"*43)
  self.m.write(self.m.config,self.cfg)
  self.m.auth.write_text("# keep existing user data\n")
  self.pub=self.key()
 def tearDown(self):self.tmp.cleanup()
 def key(self):
  p=self.home/"testkey";subprocess.run(["ssh-keygen","-q","-t","rsa","-b","2048","-N","","-f",str(p)],check=True)
  return p.with_suffix(".pub").read_text()
 def test_issue_consume_replay_revoke(self):
  id,code=self.m.issue(self.cfg,now=1000)
  self.assertTrue(code.startswith("HR1."))
  b=self.m.auth.read_text();self.assertIn('restrict,expiry-time=',b);self.assertNotIn('port-forwarding',b)
  self.m.activate(id,self.pub,now=1001)
  b=self.m.auth.read_text();self.assertIn("harness-remote:"+id+":device",b)
  self.assertFalse(self.m.active(id+"x"));self.assertTrue(self.m.active(id))
  with self.assertRaises(ValueError):self.m.activate(id,self.pub,now=1002)
  self.m.revoke(id)
  self.assertFalse(self.m.active(id));self.assertEqual(self.m.auth.read_text(),"# keep existing user data\n")
 def test_expiry_invalid(self):
  id,_=self.m.issue(self.cfg,now=1000)
  with self.assertRaises(ValueError):self.m.activate(id,self.pub,now=1301)
  with self.assertRaises(ValueError):self.m.activate(id,"ssh-rsa abc\ncommand=evil",now=1001)
  self.assertFalse(self.m.active(id))
 def test_loopback_guard(self):
  with socket.socket() as listener:
   listener.bind(("127.0.0.1",0));listener.listen()
   h.check_loopback(listener.getsockname()[1])
  with patch("harness_pair.subprocess.run",return_value=subprocess.CompletedProcess([],0,"LISTEN 0 128 0.0.0.0:3080 0.0.0.0:*\n","")):
   with self.assertRaises(ValueError):h.check_loopback(3080)
 def test_slots(self):
  id="a"*32
  with contextlib.ExitStack() as stack:
   for _ in range(8):stack.enter_context(self.m.proxy_slot(id))
   with self.assertRaises(ValueError):stack.enter_context(self.m.proxy_slot(id))
  with self.m.proxy_slot(id):pass
 def test_policy(self):
  self.assertEqual(h.command_kind("bootstrap","harness-pair"),"activate")
  self.assertEqual(h.command_kind("device","harness-proxy"),"proxy")
  self.assertEqual(h.command_kind("device","harness-token"),"token")
  for c in ("cat /etc/passwd","harness-proxy 8.8.8.8:80","harness-token; id","", "harness-pair"):
   with self.assertRaises(ValueError):h.command_kind("device",c)
if __name__=="__main__":unittest.main()
