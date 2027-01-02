"""Puts page.html, with its fonts and pictures inside, into ShotPageHtml.java. Run after changing the page: python3 make.py"""
import base64, json, os, re
here = os.path.dirname(os.path.abspath(__file__))
out = os.path.join(here, '../../TeamCode/src/main/java/org/firstinspires/ftc/teamcode/shottuner/ShotPageHtml.java')
kind = {'woff2': 'font/woff2', 'png': 'image/png', 'webp': 'image/webp'}


def inside(m):   # the robot has no internet, so "asset:name" becomes the file itself
    data = open(os.path.join(here, 'assets', m[1]), 'rb').read()
    return 'data:' + kind[m[1].split('.')[-1]] + ';base64,' + base64.b64encode(data).decode()


page = re.sub(r'asset:([\w.-]+)', inside, '\n'.join(open(os.path.join(here, 'page.html'), encoding='utf8').read().splitlines()) + '\n')
# one Java text may hold 65535 bytes at most, so the page is cut into parts
parts = [page[i:i + 20000] for i in range(0, len(page), 20000)]
text = ''.join('\n            .append(' + json.dumps(p) + ')' for p in parts)   # non-English letters become \uXXXX, safe in any editor
open(out, 'w').write('package org.firstinspires.ftc.teamcode.shottuner;\n\n/** Made from shot-tuner/page/page.html by make.py. Do not edit here. Font: Sofia Sans, SIL Open Font License 1.1, see shot-tuner/page/assets/OFL.txt. Field picture: AdvantageScopeAssets, (c) Littleton Robotics, see field-LICENSE.txt there. */\nfinal class ShotPageHtml {\n    private ShotPageHtml() { }\n\n    static final String TEXT = new StringBuilder()' + text + '\n            .toString();\n}\n')
