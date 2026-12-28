#!/usr/bin/env python3
"""Synthetic parser and atomic-publication contracts: no build, dependencies or real delivery."""
import hashlib
import io
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import zipfile

import package_prism as prism
from verify_canonical_package import CLASSES, DIMENSION, validate_canonical_jar


def synthetic_jar(*, wrong=None):
    data = {'type': 'underwater_city:abyssal', 'generator': {'type': 'underwater_city:metropolis', 'generator_version': 12}}
    if wrong == 'version':
        data['generator']['generator_version'] = 11
    if wrong == 'generator':
        data['generator']['type'] = 'underwater_city:city'
    writer = io.BytesIO()
    with zipfile.ZipFile(writer, 'w') as jar:
        jar.writestr(DIMENSION, json.dumps(data))
        jar.writestr(CLASSES + 'AbyssalCityMod.class', b'\x01\x00\x0ametropolis')
        jar.writestr(CLASSES + 'AbyssalChunkGenerator.class', b'm_100_')
        jar.writestr(CLASSES + 'planning/CityPlanner.class', b'unit fixture')
        if wrong != 'legacy':
            jar.writestr(CLASSES + 'MetropolisChunkGenerator.class', b'markPosForPostprocessing' if wrong == 'dev' else b'm_001_')
            jar.writestr(CLASSES + 'planning/MetropolisPlanner.class', b'unit fixture')
        jar.writestr('META-INF/mods.toml', '[[mods]]\nmodId = "underwater_city"\n')
    return writer.getvalue()


class PrismContracts(unittest.TestCase):
    def test_exact_canonical_and_reobfuscated_generator_required(self):
        prism.validate_production_jar(synthetic_jar())
        for wrong in ('legacy', 'dev', 'version', 'generator'):
            body = synthetic_jar(wrong=wrong)
            with self.subTest(wrong=wrong), self.assertRaises(ValueError):
                prism.validate_production_jar(body)
            if wrong != 'dev':
                with zipfile.ZipFile(io.BytesIO(body)) as jar, self.assertRaises(ValueError):
                    validate_canonical_jar(jar)

    def test_log_binds_exact_runtime_bytes_to_completed_source(self):
        body = synthetic_jar()
        source = 'a' * 64
        digest = hashlib.sha256(body).hexdigest()
        proof = (f'Prototype source input SHA-256: {source}\n> Task :reobfJar\nABYSSAL_REOBF_JAR_SHA256 {digest}\n'
                 f'BUILD SUCCESSFUL in 5s\nABYSSAL_WRAPPER_COMPLETE source_sha256={source}\n')
        self.assertEqual(source, prism.verify_build_binding(proof, body))
        for log, candidate in ((proof, body+b'changed'), (proof.replace('COMPLETE', 'PENDING'), body),
                               (proof.replace(digest, 'c' * 64), body), (proof.replace(':reobfJar', ':reobfJar UP-TO-DATE'), body)):
            with self.assertRaises(ValueError):
                prism.verify_build_binding(log, candidate)

    def test_validation_failure_leaves_no_delivery_and_retry_does_not_replace(self):
        with tempfile.TemporaryDirectory(dir=Path.home() / '.tmp') as directory:
            root = Path(directory)
            output = root / 'SYNTHETIC-OUTPUT'
            # Mock the encoder and archive verifier; exercise only the filesystem publication contract.
            with patch.object(prism.zipfile, 'ZipFile'), patch.object(prism, 'validate_archive', side_effect=ValueError('invalid')):
                with self.assertRaisesRegex(ValueError, 'invalid'):
                    prism.publish_archive(output, {'synthetic': b'test'})
                self.assertEqual([], list(root.iterdir()))
            with patch.object(prism.zipfile, 'ZipFile'), patch.object(prism, 'validate_archive'):
                prism.publish_archive(output, {'synthetic': b'test'})
                self.assertEqual([output], list(root.iterdir()))
                with self.assertRaises(FileExistsError):
                    prism.publish_archive(output, {})
            competing = root / 'SYNTHETIC-COMPETITOR'
            with patch.object(prism.zipfile, 'ZipFile'), patch.object(prism, 'validate_archive',
                    side_effect=lambda *_: competing.write_text('competing result')):
                with self.assertRaises(FileExistsError):
                    prism.publish_archive(competing, {})
            self.assertEqual('competing result', competing.read_text())
            self.assertCountEqual([output, competing], list(root.iterdir()))


if __name__ == '__main__':
    unittest.main()
