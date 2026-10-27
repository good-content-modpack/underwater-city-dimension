#!/usr/bin/env python3
"""Authored verification scope contract, not generated-JAR/native acceptance.

Only two exact local ForgeGradle output coordinates are trusted. All existing
component verification data (published artifacts, tools and POMs included) is
fingerprinted independently of XML formatting; only the obsolete generated AT
JAR checksum was removed. Exactly four additive authored-palette components are
separately fingerprinted; their removal, duplication or alteration is rejected. This does not assert that ForgeGradle's separate
maven_downloader cache is fully covered by Gradle component verification.
"""
import copy
import hashlib
import json
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
NS = {'v': 'https://schema.gradle.org/dependency-verification'}
BASE_VERSION = '1.20.1-47.4.13_mapped_official_1.20.1'
AT_SHA1 = '60901fbaa4076d11c8560218b62731cdaf0a3cad'
AT_VERSION = BASE_VERSION + '_at_' + AT_SHA1
# Original committed components, minus ONLY the generated AT JAR artifact.
COMPONENTS_SHA256 = '949ec15c28c4a34b815698fa8a0e94e6a089e8eca88bf77db654097006f24b9b'


# Independently reviewed additive closure: raw JARs match pack SHA-1 pins;
# exact Curse POM bytes identify these coordinates and have no dependencies.
AUTHORED_COMPONENTS = {
    ('curse.maven', 'create-328085', '7178761'): 'd890d65043057ce33c7677dafd8ae34ce76f3aa65274cdf9ba2bac1fd242acd6',
    ('curse.maven', 'createdeco-509285', '6373226'): 'efd9f6c8e8f208bc78c3a345a9f790b82f6a38ebbadd583c6a245f91556e7ef1',
    ('curse.maven', 'immersive-weathering-592449', '6116941'): 'd9147686e28fea41171bdb3141d653230e4c22f2a25213caf467e4e5190edaee',
    ('curse.maven', 'moonlight-499980', '8261419'): 'ef474285cad3a164037bf788d02fa38668b4593ffd6eae060f2bd7a71afe3381',
}

def coordinate(version):
    return ('net.minecraftforge', 'forge', version, 'forge-' + version + '.jar')


def trusted_coordinates(document):
    result = []
    for node in document.findall('v:configuration/v:trusted-artifacts/v:trust', NS):
        if set(node.attrib) != {'group', 'name', 'version', 'file', 'reason'} or not node.get('reason', '').strip():
            raise ValueError('Trust must have exact group/name/version/file/reason, no regex or implicit wildcard')
        result.append(tuple(node.get(key) for key in ('group', 'name', 'version', 'file')))
    return result


def canonical(node):
    return [node.tag, sorted(node.attrib.items()), [canonical(child) for child in node]]


def validate(document, authored_at):
    if hashlib.sha1(authored_at).hexdigest() != AT_SHA1:
        raise ValueError('Authored AT SHA-1 differs from the exact trusted derivative suffix')
    allowed = [coordinate(BASE_VERSION), coordinate(AT_VERSION)]
    if sorted(trusted_coordinates(document)) != sorted(allowed):
        raise ValueError('Trusted artifact scope differs from the two exact local outputs')
    if document.findtext('v:configuration/v:verify-metadata', namespaces=NS) != 'true':
        raise ValueError('Dependency metadata verification must remain enabled')
    components = copy.deepcopy(document.find('v:components', NS))
    seen = set()
    for node in list(components):
        key = tuple(node.get(k) for k in ('group', 'name', 'version'))
        if key in AUTHORED_COMPONENTS:
            actual = hashlib.sha256(json.dumps(canonical(node), separators=(',', ':')).encode()).hexdigest()
            if key in seen or actual != AUTHORED_COMPONENTS[key]:
                raise ValueError('Authored dependency pins changed or duplicated')
            seen.add(key)
            components.remove(node)
    if seen != set(AUTHORED_COMPONENTS):
        raise ValueError('Authored dependency pin removed or coordinate changed')
    # This remains the ORIGINAL committed-component digest, not a rebaseline.
    digest = hashlib.sha256(json.dumps(canonical(components), separators=(',', ':')).encode()).hexdigest()
    if digest != COMPONENTS_SHA256:
        raise ValueError('Published artifact/tool/POM verification data changed')


class DependencyVerificationContract(unittest.TestCase):
    def setUp(self):
        self.document = ET.parse(ROOT / 'gradle/verification-metadata.xml').getroot()
        self.at = (ROOT / 'src/main/resources/META-INF/accesstransformer.cfg').read_bytes()

    def test_exact_local_scope_and_all_remaining_pins(self):
        validate(self.document, self.at)
        wrapper = (ROOT / 'gradle/wrapper/gradle-wrapper.properties').read_text()
        self.assertIn('distributionSha256Sum=a4b4158601f8636cdeeab09bd76afb640030bb5b144aafe261a5e8af027dc612', wrapper)

    def test_unrelated_versions_hashes_published_inputs_and_poms_not_trusted(self):
        trusted = trusted_coordinates(self.document)
        for candidate in (
            coordinate(BASE_VERSION.replace('47.4.13', '47.4.22')),
            coordinate(BASE_VERSION + '_at_' + '0' * 40),
            coordinate('1.20.1-47.4.13'),
            ('net.minecraftforge', 'forge', AT_VERSION, 'forge-' + AT_VERSION + '.pom'),
            ('net.minecraftforge', 'accesstransformers', '8.2.14', 'accesstransformers-8.2.14-fatjar.jar'),
            ('foreign.group', *coordinate(AT_VERSION)[1:]),
        ):
            with self.subTest(candidate=candidate):
                self.assertNotIn(candidate, trusted)

    def test_at_change_does_not_silently_expand_trust(self):
        with self.assertRaisesRegex(ValueError, 'AT SHA-1'):
            validate(self.document, self.at + b'\n# changed input\n')

    def test_changed_trust_coordinates_or_regex_are_rejected(self):
        for key, value in [('group', '.*'), ('name', '.*'), ('version', BASE_VERSION + '.*'),
                           ('file', '.*'), ('regex', 'true')]:
            document = copy.deepcopy(self.document)
            node = document.findall('v:configuration/v:trusted-artifacts/v:trust', NS)[1]
            node.set(key, value)
            with self.subTest(key=key), self.assertRaises(ValueError):
                validate(document, self.at)

    def test_published_pin_removal_change_and_metadata_disable_are_rejected(self):
        for change in ('remove', 'digest', 'metadata'):
            document = copy.deepcopy(self.document)
            artifact = document.find('v:components/v:component/v:artifact', NS)
            if change == 'remove':
                artifact.remove(artifact[0])
            elif change == 'digest':
                artifact[0].set('value', '0' * 64)
            else:
                document.find('v:configuration/v:verify-metadata', NS).text = 'false'
            with self.subTest(change=change), self.assertRaises(ValueError):
                validate(document, self.at)

    def test_authored_pin_removal_change_and_duplicate_are_rejected(self):
        for change in ('remove', 'digest', 'duplicate', 'coordinate'):
            document = copy.deepcopy(self.document)
            parent = document.find('v:components', NS)
            node = parent[-1]
            if change == 'remove': parent.remove(node)
            elif change == 'digest': node[0][0].set('value', '0' * 64)
            elif change == 'duplicate': parent.append(copy.deepcopy(node))
            else: node.set('version', 'unapproved')
            with self.subTest(change=change), self.assertRaises(ValueError):
                validate(document, self.at)

    def test_adding_duplicate_or_published_trust_is_rejected(self):
        for version in (AT_VERSION, '1.20.1-47.4.13'):
            document = copy.deepcopy(self.document)
            parent = document.find('v:configuration/v:trusted-artifacts', NS)
            node = copy.deepcopy(parent[1])
            node.set('version', version)
            node.set('file', 'forge-' + version + '.jar')
            parent.append(node)
            with self.subTest(version=version), self.assertRaises(ValueError):
                validate(document, self.at)


if __name__ == '__main__':
    unittest.main()
