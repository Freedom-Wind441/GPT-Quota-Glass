import json, os, pathlib, stat, subprocess, sys, tempfile
root=pathlib.Path(__file__).resolve().parents[1]
script=root/'tools/claude_status_export.py'
with tempfile.TemporaryDirectory() as d:
 target=pathlib.Path(d)/'claude.json'
 original={'cwd':'/private/project','session_id':'secret-session','rate_limits':{'five_hour':{'used_percentage':0,'resets_at':2000000000},'seven_day':{'used_percentage':42.5},'spend_limit':{'used_usd':100}}}
 result=subprocess.run([sys.executable,str(script),str(target)],input=json.dumps(original),text=True,capture_output=True)
 assert result.returncode==0,result.stderr
 body=json.loads(target.read_text(encoding="utf-8"))
 assert body['format']=='quota-glass-claude-statusline-v1'
 assert body['rate_limits']['five_hour']['used_percentage']==0
 assert body['rate_limits']['seven_day']['used_percentage']==42.5
 assert 'cwd' not in body and 'session_id' not in body and 'spend_limit' not in body['rate_limits']
 assert stat.S_IMODE(target.stat().st_mode)==0o600
 before=target.read_bytes()
 result=subprocess.run([sys.executable,str(script),str(target)],input='bad json',text=True,capture_output=True)
 assert result.returncode!=0 and target.read_bytes()==before
 print('PASS sanitized Claude statusline export and failed-write preservation')
