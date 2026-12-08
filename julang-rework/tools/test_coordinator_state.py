#!/usr/bin/env python3
"""Synthetic launcher-state regression tests; never invokes an implementation agent."""
import json
import tempfile
import time
import unittest
from pathlib import Path
from manage import Manager


class WorkerStateTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(prefix='julang-worker-state-')
        self.addCleanup(self.tmp.cleanup)
        self.m = object.__new__(Manager)
        self.m.state_file = Path(self.tmp.name) / 'state.json'
        self.m.state = {
            'integration_branch': 'julang/rework-integration',
            'baseline': 'synthetic-baseline',
            'packages': {
                'W02': {'status': 'prepared', 'expected_head': 'synthetic-old'},
                'W05': {'status': 'prepared', 'path': 'synthetic-W05', 'base': 'synthetic-base', 'expected_head': 'synthetic-base'},
                'W06': {'status': 'prepared', 'path': 'synthetic-W06', 'base': 'synthetic-base', 'expected_head': 'synthetic-base'},
            },
        }
        self.m.pkgs = {p: {} for p in self.m.state['packages']}
        self.m.clean = lambda: None
        self.m.cli = lambda: None
        self.m.save()

    def disk(self):
        return json.loads(self.m.state_file.read_text())

    def write(self, state):
        self.m.state_file.write_text(json.dumps(state))

    def test_preserves_external_integration_and_metadata_after_worker_exit(self):
        def worker(package, snapshot):
            state = self.disk()
            state['packages']['W02'] = {'status': 'integrated', 'expected_head': 'synthetic-sealed', 'review': 'synthetic-reviewed', 'integrated': 'synthetic-merge'}
            state['coordinator_note'] = 'External update must survive'
            self.write(state)
            return package, 0, 'synthetic.log'
        self.m.run_one = worker
        self.m.run_many(['W05'], 1)
        state = self.disk()
        self.assertEqual(state['packages']['W02']['status'], 'integrated')
        self.assertEqual(state['packages']['W02']['review'], 'synthetic-reviewed')
        self.assertEqual(state['coordinator_note'], 'External update must survive')
        self.assertEqual(state['packages']['W05']['status'], 'ran')
        self.assertEqual(state['packages']['W05']['worker_exit'], 0)

    def test_same_package_external_change_is_not_overwritten(self):
        def worker(package, snapshot):
            state = self.disk()
            state['packages'][package]['status'] = 'sealed'
            state['packages'][package]['expected_head'] = 'synthetic-unexpected-commit'
            self.write(state)
            return package, 0, 'synthetic.log'
        self.m.run_one = worker
        with self.assertRaisesRegex(ValueError, 'changed while worker'):
            self.m.run_many(['W05'], 1)
        self.assertEqual(self.disk()['packages']['W05']['status'], 'sealed')
        self.assertNotIn('worker_exit', self.disk()['packages']['W05'])

    def test_failed_worker_preserves_other_package_changes(self):
        def worker(package, snapshot):
            state = self.disk()
            state['packages']['W02']['status'] = 'integrated'
            self.write(state)
            return package, 1, 'synthetic.log'
        self.m.run_one = worker
        with self.assertRaisesRegex(ValueError, 'workers stopped'):
            self.m.run_many(['W05'], 1)
        self.assertEqual(self.disk()['packages']['W02']['status'], 'integrated')
        self.assertEqual(self.disk()['packages']['W05']['worker_exit'], 1)
        self.assertEqual(self.disk()['packages']['W05']['status'], 'prepared')

    def test_two_worker_completions_preserve_both_results(self):
        self.m.run_one = lambda package, snapshot: (package, 0, 'synthetic.log')
        self.m.run_many(['W05', 'W06'], 2)
        for package in ('W05', 'W06'):
            self.assertEqual(self.disk()['packages'][package]['status'], 'ran')

    def test_changed_integration_identity_is_rejected(self):
        def worker(package, snapshot):
            state = self.disk()
            state['integration_branch'] = 'synthetic-other-integration'
            self.write(state)
            return package, 0, 'synthetic.log'
        self.m.run_one = worker
        with self.assertRaisesRegex(ValueError, 'integration identity changed'):
            self.m.run_many(['W05'], 1)
        self.assertEqual(self.disk()['integration_branch'], 'synthetic-other-integration')
        self.assertNotIn('worker_exit', self.disk()['packages']['W05'])

    def test_conflicting_worker_does_not_discard_another_completion(self):
        def worker(package, snapshot):
            if package == 'W05':
                state = self.disk()
                state['packages'][package]['status'] = 'sealed'
                self.write(state)
            else:
                # Ensure the conflicting completion is processed first.
                time.sleep(0.05)
            return package, 0, 'synthetic.log'
        self.m.run_one = worker
        with self.assertRaisesRegex(ValueError, 'changed while worker'):
            self.m.run_many(['W05', 'W06'], 2)
        state = self.disk()
        self.assertEqual(state['packages']['W05']['status'], 'sealed')
        self.assertNotIn('worker_exit', state['packages']['W05'])
        self.assertEqual(state['packages']['W06']['status'], 'ran')
        self.assertEqual(state['packages']['W06']['worker_exit'], 0)


if __name__ == '__main__':
    unittest.main()
