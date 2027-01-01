"""Puts page.html into ShotPageHtml.java. Run after changing the page: python3 make.py"""
import json, os
here = os.path.dirname(os.path.abspath(__file__))
out = os.path.join(here, '../../TeamCode/src/main/java/org/firstinspires/ftc/teamcode/shottuner/ShotPageHtml.java')
lines = open(os.path.join(here, 'page.html'), encoding='utf8').read().splitlines()
text = '\n            + '.join(json.dumps(l + '\n') for l in lines)   # non-English letters become \uXXXX, safe in any editor
open(out, 'w').write('package org.firstinspires.ftc.teamcode.shottuner;\n\n/** Made from shot-tuner/page/page.html by make.py. Do not edit here. */\nfinal class ShotPageHtml {\n    private ShotPageHtml() { }\n\n    static final String TEXT = ' + text + ';\n}\n')
