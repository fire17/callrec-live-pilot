import importlib.util
import unittest
from pathlib import Path
from unittest.mock import AsyncMock

spec = importlib.util.spec_from_file_location('pilot_host', Path(__file__).resolve().parents[1] / 'controller/live11_host.py')
host = importlib.util.module_from_spec(spec)
spec.loader.exec_module(host)

class HostBoundaryTest(unittest.TestCase):
    def test_failure_categories_never_echo_exception_content(self):
        secret_fixture = 'SYNTHETIC-SECRET-FIXTURE'
        for error in [TimeoutError(secret_fixture), PermissionError(secret_fixture), ValueError(secret_fixture), RuntimeError(secret_fixture)]:
            self.assertNotIn(secret_fixture, host.failure_category(error))
        self.assertEqual(host.failure_category(TimeoutError()), 'transport_timeout')
    def test_stage_output_contains_no_pairing_input(self):
        import io, contextlib
        out = io.StringIO()
        with contextlib.redirect_stderr(out): host.diagnostic('transport_dial_started')
        self.assertNotIn('CALLREC-LIVE', out.getvalue())
        self.assertIn('transport_dial_started', out.getvalue())
    def test_distinct_stable_identity(self):
        node = 'a' * 64
        self.assertEqual(host.client_id(node, 'agent:callrec'), host.client_id(node, 'agent:callrec'))
        self.assertTrue(host.client_id(node, 'agent:callrec').startswith('callrec-pilot-'))
        self.assertNotEqual(host.client_id(node, 'agent:callrec'), host.client_id('b' * 64, 'agent:callrec'))
    def test_other_genie_is_refused(self):
        with self.assertRaises(ValueError): host.client_id('a' * 64, 'agent:other')
    def test_node_is_validated(self):
        for node in ['x' * 64, 'a', '../private']:
            with self.assertRaises(ValueError): host.client_id(node, 'agent:callrec')
    def test_pairing_prefix_cannot_consume_another_apps_code(self):
        self.assertEqual(host.parse_pilot_line('CALLREC-LIVE ' + 'a'*64 + ':ABC234'), ('a'*64, 'ABC234'))
        with self.assertRaises(ValueError): host.parse_pilot_line('NEWLIVE ' + 'a'*64 + ':ABC234')
    def test_disabled_file_upload(self):
        self.assertEqual(host.DisabledMedia().handle({'op':'media_offer'})['error'], 'media_disabled')
    def test_runtime_refuses_unpinned_or_changed_host(self):
        import tempfile
        with tempfile.TemporaryDirectory() as d:
            r = Path(d); (r/'bridge').mkdir(); (r/'bridge/genie_host.py').write_text('# synthetic source only\n')
            with self.assertRaises(ValueError): host.runtime(r)
            with self.assertRaises(ValueError): host.runtime(r, '0'*64)
    def test_missing_runtime_is_not_readiness(self):
        with self.assertRaises(ValueError): host.runtime(Path('/nonexistent-newlive-test-fixture'))

class RunBoundaryTest(unittest.IsolatedAsyncioTestCase):
    async def test_metadata_is_warmed_before_a_single_authenticated_dial(self):
        events = []
        class Fake:
            @staticmethod
            def genie_title(genie): events.append('metadata'); return 'synthetic-title'
            @staticmethod
            async def iroh_dial(*a, **kw): events.append('dial'); return 'fake-link'
            @staticmethod
            async def do_pair(line, *, dial, phone_file, genie):
                await dial('a'*64, None, 'SYNTHETIC', genie=genie); return phone_file
        async def fake_dial(selected, *args, **kwargs): return await selected.iroh_dial(*args, **kwargs)
        await host.pair_once(Fake, 'CALLREC-LIVE ' + 'a'*64 + ':ABC234', Path('/fixture/phone.json'), dial_impl=fake_dial)
        self.assertEqual(events, ['metadata','dial'])
    async def test_existing_session_helper_receives_isolated_private_paths(self):
        class Fake:
            load_phone = staticmethod(lambda p: {'node':'a'*64,'genie':'agent:callrec'})
            read_secret = staticmethod(lambda p: 'test-only-not-a-real-credential')
            make_connect = staticmethod(lambda *a, **kw: 'fixture-connect')
            run_forever = AsyncMock()
            class Bridge:
                def __init__(self, port, **kw): self.port=port;self.kw=kw
        await host.run(Fake, Path('/fixture/phone.json'), Path('/fixture/secret'), 8790)
        args, kw = Fake.run_forever.call_args
        self.assertEqual(args[1].kw['genie'],'agent:callrec')
        self.assertEqual(args[1].kw['secret_path'],Path('/fixture/secret'))
        self.assertEqual(kw['session_kw']['media'].handle({})['error'],'media_disabled')

if __name__ == '__main__': unittest.main()
