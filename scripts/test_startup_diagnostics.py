#!/usr/bin/env python3
import unittest
from unittest.mock import patch,Mock
from startup_diagnostics import classified_lines,optional_groups,BASE,FORGE_LIBRARIES
from verify_runtime_log import findings

def line(value):
    severity,logger,message=value
    return f'[00:00:01] [main/{severity}] [{logger}]: {message}'

class PinnedStartupDiagnostics(unittest.TestCase):
    def test_unverified_dependency_never_exempt(self):
        text='\n'.join(line(v) for group in optional_groups() for v in group)
        self.assertEqual({},classified_lines(text,False))
    def test_complete_pinned_startup_groups_only(self):
        for group in optional_groups():
            text='\n'.join(map(line,group))
            accepted = classified_lines(text, True)
            self.assertEqual(sum(value[0] == 'WARN' for value in group), len(accepted))
            self.assertTrue(all('/WARN]' in text.splitlines()[index-1] for index in accepted))
            summary = text + '\nAll 8 required tests passed :)\n'
            self.assertEqual(any(value[0] == 'ERROR' for value in group), bool(findings(summary, 8, accepted)))
    def test_partial_repeat_other_target_logger_and_runtime_fail(self):
        group=optional_groups()[1]; text='\n'.join(map(line,group))
        for invalid in (line(group[0]),text+'\n'+line(group[0]),text.replace('OptionInstance','UnknownClientClass'),text.replace('main/ERROR','Server thread/ERROR'),'Started game test server\n'+text):
            with self.subTest(invalid=invalid): self.assertEqual({},classified_lines(invalid,True))
    def test_verified_library_hash_short_directory_and_scope(self):
        library='javafmllanguage'; sha=FORGE_LIBRARIES[library]
        path=BASE/'gradle-home/caches/modules-2/files-2.1/net.minecraftforge'/library/'1.20.1-47.4.13'/sha.lstrip('0')/(library+'-1.20.1-47.4.13.jar')
        message=f'Mod file {path} is missing mods.toml file'
        value=('WARN','net.minecraftforge.fml.loading.moddiscovery.ModFileParser/LOADING',message)
        with patch('pathlib.Path.is_file',return_value=True),patch('pathlib.Path.read_bytes',return_value=b'verified test input'),patch('startup_diagnostics.hashlib.sha1',return_value=Mock(hexdigest=lambda:sha)):
            self.assertEqual(1,len(classified_lines(line(value))))
            self.assertEqual({},classified_lines(line(value)+'\n'+line(value)))
            self.assertEqual({},classified_lines(line(('ERROR',value[1],message))))
            self.assertEqual({},classified_lines(line((value[0],value[1],message.replace('47.4.13','47.4.99')))))
            self.assertEqual({},classified_lines(line((value[0],value[1],message.replace(str(BASE),'/foreign/root')))))
        with patch('pathlib.Path.is_file',return_value=True),patch('pathlib.Path.read_bytes',return_value=b'corrupt'):
            self.assertEqual({},classified_lines(line(value)))
    def test_union_resource_uses_exact_basename_and_single_observation(self):
        name='forge-1.20.1-47.4.13_mapped_official_1.20.1.jar'
        path=BASE/'gradle-home'/'cache'/name
        def warning(path):
            return line(('WARN','net.minecraft.server.packs.VanillaPackResourcesBuilder/',
                         f"Assets URL 'union:{path}%231!/assets/.mcassetsroot' uses unexpected schema"))
        with patch('pathlib.Path.is_file',return_value=True):
            exact=warning(path)
            self.assertEqual(1,len(classified_lines(exact)))
            self.assertEqual({},classified_lines(exact+'\n'+exact))
            self.assertEqual({},classified_lines(warning(path.with_name('other'+name))))
    def test_diagnostics_cannot_waive_failed_tests_dummy_or_lag(self):
        text='\n'.join(line(v) for group in optional_groups() for v in group)
        classifications=classified_lines(text,True)
        self.assertTrue(findings(text,8,classifications))
        for diagnostic in ('Tried to load a DUMMY block entity','Failed to load registry','Unexpected registry error'):
            full=text+'\nAll 8 required tests passed :)\n'+f'[00:00:05] [Server thread/WARN] [runtime/]: {diagnostic}'
            self.assertTrue(findings(full,8,classified_lines(full,True)))

    def test_warning_group_provenance_labels_never_waive_an_error(self):
        group = optional_groups()[1]
        text = '\n'.join(map(line, group))
        accepted = classified_lines(text, True)
        self.assertNotIn(1, accepted)
        self.assertTrue(findings(text + '\nAll 8 required tests passed :)', 8, accepted))
        warning_group = optional_groups()[0]
        warning_text = '\n'.join(map(line, warning_group))
        for text in (warning_text, warning_text + '\n' + warning_text,
                     warning_text.replace('mixin/', 'other/')):
            self.assertEqual([], findings(text + '\nAll 8 required tests passed :)', 8,
                                          classified_lines(text, True)))
        self.assertEqual({}, classified_lines(warning_text, False))
        self.assertEqual({}, classified_lines(warning_text + '\n' + warning_text, True))

if __name__=='__main__': unittest.main()
