import unittest
import harness_token_sync as m

A = '0123456789abcdef0123456789abcdef'
B = 'fedcba9876543210fedcba9876543210'
S = (A, 123)
T = (B, 456)
URL = 'http://127.0.0.1:3080/?token=Example-token_123'
TOKEN = 'Example-token_123'

class SyncTests(unittest.TestCase):
    def test_unique_token(self):
        self.assertEqual(m.extract_token('dsh web: ' + URL + '\n' + URL), TOKEN)
    def test_absent_and_remote_urls(self):
        for s in ('no token', 'http://evil.test:3080/?token=abc', 'http://localhost:3080/?other=abc', 'http://localhost:3080/?token=x&extra=abc'):
            self.assertIsNone(m.extract_token(s))
    def test_nested_remote_link_rejected(self):
        self.assertIsNone(m.extract_token('http://evil.test/?redirect='+URL))
    def test_ansi_colored_startup_url(self):
        self.assertEqual(m.extract_token('dsh web: \x1b[32m'+URL+'\x1b[0m'), TOKEN)
    def test_ambiguous_token(self):
        self.assertIsNone(m.extract_token(URL + '\nhttp://localhost:3080/?token=other'))
    def test_invalid_state(self):
        self.assertIsNone(m.parse_snapshot('ActiveState=failed\nMainPID=123\nInvocationID=' + A))
        self.assertIsNone(m.parse_snapshot('ActiveState=active\nMainPID=0\nInvocationID=' + A))
        self.assertEqual(m.parse_snapshot('MainPID=123\nActiveState=active\nInvocationID=' + A), S)
    def call(self, states, old=None, journal=URL):
        states = iter(states)
        writes = []
        reads = []
        cache = []
        def snapshot():
            return next(states)
        result = m.synchronize(snapshot, lambda inv: (reads.append(inv), journal)[1], lambda: old, lambda t: (writes.append(t), True)[1], None, cache.append)
        return result, writes, reads, cache
    def test_new_token(self):
        r,w,rd,c = self.call([S,S,S],old='Old-token')
        self.assertEqual((r,w,rd),(m.UPDATED,[TOKEN],[A]))
        self.assertEqual(c,[m.cache_record(S,TOKEN)])
    def test_unchanged_token(self):
        r,w,rd,c = self.call([S,S],old=TOKEN)
        self.assertEqual((r,w,rd),(m.UNCHANGED,[],[A]))
        self.assertEqual(c,[m.cache_record(S,TOKEN)])
    def test_restart_race_before_write(self):
        r,w,rd,c=self.call([S,T],old='Old')
        self.assertEqual((r,w,c),(m.DEFERRED,[],[]))
    def test_restart_race_after_write_does_not_cache(self):
        r,w,rd,c=self.call([S,S,T],old='Old')
        self.assertEqual((r,w,c),(m.DEFERRED,[TOKEN],[]))
    def test_cache_fast_path(self):
        result=m.synchronize(lambda:S,lambda _:self.fail('cached invocation should not re-read log'),lambda:TOKEN,lambda _:self.fail('must not rewrite'),m.cache_record(S,TOKEN),lambda _:self.fail('must not rewrite cache'))
        self.assertEqual(result,m.UNCHANGED)
    def test_cache_cannot_mask_changed_token(self):
        writes=[]
        result=m.synchronize(lambda:S,lambda _:URL,lambda:'Wrong-token',lambda t:(writes.append(t),True)[1],m.cache_record(S,TOKEN),lambda _:None)
        self.assertEqual((result,writes),(m.UPDATED,[TOKEN]))
    def test_failed_writer_no_cache(self):
        result=m.synchronize(lambda:S,lambda _:URL,lambda:'Wrong',lambda _:False,None,lambda _:self.fail('must not cache failure'))
        self.assertEqual(result,m.FAILED)
    def test_inactive_does_not_consume_journal(self):
        result=m.synchronize(lambda:None,lambda _:self.fail('inactive process'),lambda:None,lambda _:self.fail('inactive process'),None,lambda _:None)
        self.assertEqual(result,m.DEFERRED)
    def test_unsafe_log_never_updates(self):
        r,w,rd,c=self.call([S],journal='http://evil.test:3080/?token=abc')
        self.assertEqual((r,w,c),(m.DEFERRED,[],[]))

if __name__ == '__main__':
    unittest.main()
