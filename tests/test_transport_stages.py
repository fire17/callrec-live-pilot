"""Synthetic-only transport awaits: no real endpoint, credentials, DNS or phone."""
import asyncio
import contextlib
import importlib.util
import io
import json
import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace

spec = importlib.util.spec_from_file_location('pilot_staged_host', Path(__file__).resolve().parents[1] / 'controller/live11_host.py')
host = importlib.util.module_from_spec(spec)
spec.loader.exec_module(host)

class TransportStagesTest(unittest.IsolatedAsyncioTestCase):
    def fixtures(self, fail='', refused=False):
        calls = {'close':0,'auth_write':0,'bind':0,'connect':0}
        def maybe(stage):
            if stage == fail: raise TimeoutError('SYNTHETIC_AUTH_MUST_NOT_APPEAR')
        async def bind(options):
            calls['bind']+=1; maybe('bind'); return endpoint
        async def connect(addr, alpn):
            calls['connect']+=1; maybe('connect'); return connection
        async def open_bi(): maybe('stream'); return SimpleNamespace(send=lambda:'send',recv=lambda:'recv')
        async def close(): calls['close']+=1
        async def write_frame(send, hello):
            calls['auth_write']+=1
            self.assertEqual(hello['auth'],'SYNTHETIC_AUTH_MUST_NOT_APPEAR'); maybe('write')
        async def read_frame(recv):
            maybe('read'); return {'error':'auth'} if refused else {'ok':True}
        def relay(node): maybe('relay'); return 'https://synthetic.invalid'
        def check(hello):
            if hello.get('error'): raise ValueError('synthetic refusal')
        def link(*args):return SimpleNamespace(hello=args[4],close=close)
        endpoint = SimpleNamespace(connect=connect,close=close)
        connection = SimpleNamespace(open_bi=open_bi)
        iro = SimpleNamespace(iroh_ffi=SimpleNamespace(uniffi_set_event_loop=lambda loop:None),
            Endpoint=SimpleNamespace(bind=bind),EndpointOptions=lambda **kwargs:kwargs,
            preset_n0=lambda:'synthetic-preset',EndpointAddr=lambda *args:args,
            EndpointId=SimpleNamespace(from_string=lambda node:node))
        helper = SimpleNamespace(DIAL_TIMEOUT=15,relay_of=relay,genie_title=lambda genie:'synthetic-title',
            genie_whatsapp=lambda genie:{},write_frame=write_frame,read_frame=read_frame,
            IrohLink=link,check_hello=check)
        return helper,iro,calls

    async def invoke(self, fail='', refused=False):
        helper,iro,calls=self.fixtures(fail,refused)
        out=io.StringIO(); failure=None
        with contextlib.redirect_stderr(out):
            try:
                await host.diagnostic_dial(helper,'a'*64,None,'SYNTHETIC_AUTH_MUST_NOT_APPEAR',iro=iro)
            except Exception as e:failure=e
        self.assertNotIn('SYNTHETIC_AUTH_MUST_NOT_APPEAR',out.getvalue())
        stages=[json.loads(line)['pilot_stage'] for line in out.getvalue().splitlines()]
        return stages,calls,failure

    async def test_happy_path_separates_connected_from_authenticated(self):
        stages,calls,error=await self.invoke()
        self.assertIsNone(error)
        self.assertEqual(calls['connect'],1); self.assertEqual(calls['auth_write'],1)
        self.assertLess(stages.index('transport_connected'),stages.index('auth_write_started'))
        self.assertLess(stages.index('auth_written'),stages.index('hello_received'))
        self.assertNotIn('pair_saved',stages)  # A successful hello is not persisted binding proof.

    async def assert_timeout(self, failure_stage, last_stage, expected_auth):
        stages,calls,error=await self.invoke(failure_stage)
        self.assertIsInstance(error,TimeoutError)
        self.assertEqual(stages[-1],last_stage)
        self.assertEqual(calls['auth_write'],expected_auth)
        self.assertEqual(calls['bind'],1)
        self.assertEqual(calls['close'],0 if failure_stage=='bind' else 1)
    async def test_bind_timeout(self): await self.assert_timeout('bind','endpoint_bind_started',0)
    async def test_discovery_timeout(self): await self.assert_timeout('relay','relay_lookup_started',0)
    async def test_connect_timeout(self): await self.assert_timeout('connect','connect_started',0)
    async def test_stream_timeout(self): await self.assert_timeout('stream','stream_open_started',0)
    async def test_auth_write_timeout(self): await self.assert_timeout('write','auth_write_started',1)
    async def test_hello_timeout(self): await self.assert_timeout('read','hello_read_started',1)
    async def test_failed_transport_never_creates_a_pairing_store(self):
        for failure_stage in ['bind','relay','connect','stream','write','read']:
            with self.subTest(stage=failure_stage), tempfile.TemporaryDirectory() as d:
                helper,iro,calls=self.fixtures(failure_stage)
                store=Path(d)/'phone.json'
                async def do_pair(line, *, dial, phone_file, genie):
                    await dial('a'*64,None,'SYNTHETIC_AUTH_MUST_NOT_APPEAR',genie=genie)
                    phone_file.write_text('synthetic-saved-state')
                helper.do_pair=do_pair
                async def instrumented(selected,*args,**kwargs):return await host.diagnostic_dial(selected,*args,**kwargs,iro=iro)
                with contextlib.redirect_stderr(io.StringIO()), self.assertRaises(TimeoutError):
                    await host.pair_once(helper,'CALLREC-LIVE '+'a'*64+':ABC234',store,dial_impl=instrumented)
                self.assertFalse(store.exists())
                self.assertLessEqual(calls['auth_write'],1)
    async def test_refused_hello_is_closed_not_persisted(self):
        stages,calls,error=await self.invoke(refused=True)
        self.assertIsInstance(error,ValueError); self.assertEqual(calls['close'],1)
        self.assertEqual(stages[-1],'hello_received'); self.assertNotIn('pair_saved',stages)

class NoClobberTest(unittest.IsolatedAsyncioTestCase):
    async def test_existing_store_prevents_even_metadata_lookup(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d)/'phone.json';p.write_text('synthetic-existing-state')
            with self.assertRaises(FileExistsError):
                await host.pair_once(SimpleNamespace(),'CALLREC-LIVE '+'a'*64+':ABC234',p)
            self.assertEqual(p.read_text(),'synthetic-existing-state')
    async def test_broken_symlink_store_is_not_followed_or_replaced(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d)/'phone.json';p.symlink_to(Path(d)/'missing')
            with self.assertRaises(FileExistsError):
                await host.pair_once(SimpleNamespace(),'CALLREC-LIVE '+'a'*64+':ABC234',p)
            self.assertTrue(p.is_symlink())

if __name__ == '__main__':unittest.main()
