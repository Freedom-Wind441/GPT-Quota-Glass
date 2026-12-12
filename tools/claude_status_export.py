#!/usr/bin/env python3
"""Export only Claude Code status-line quota windows to an explicit local file.

Configure as a Claude Code statusLine command with a private file path argument.
No network, credentials, transcript paths, prompts, model names or account IDs.
"""
import json
import math
import os
import pathlib
import sys
import tempfile
import time

MAX_BYTES = 262144

def main():
    if len(sys.argv) != 2:
        raise ValueError('Provide an output JSON path')
    raw = sys.stdin.buffer.read(MAX_BYTES + 1)
    if len(raw) > MAX_BYTES:
        raise ValueError('Input is too large')
    body = json.loads(raw)
    limits = body.get('rate_limits') if isinstance(body, dict) else None
    if not isinstance(limits, dict):
        raise ValueError('No rate_limits object in status line')
    selected = {}
    for key in ('five_hour', 'seven_day'):
        window = limits.get(key)
        if not isinstance(window, dict):
            continue
        filtered = {}
        pct = window.get('used_percentage')
        if isinstance(pct, (float, int)) and not isinstance(pct, bool) and math.isfinite(pct) and 0 <= pct <= 100:
            filtered['used_percentage'] = pct
        reset = window.get('resets_at')
        if isinstance(reset, (float, int)) and not isinstance(reset, bool) and math.isfinite(reset) and int(reset) == reset and 0 < reset <= 4102444800:
            filtered['resets_at'] = int(reset)
        selected[key] = filtered
    result = {'format':'quota-glass-claude-statusline-v1', 'captured_at_ms':int(time.time()*1000), 'rate_limits':selected}
    path = pathlib.Path(sys.argv[1]).expanduser()
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, temp = tempfile.mkstemp(prefix='.quota-', dir=str(path.parent))
    try:
        with os.fdopen(fd, 'w', encoding='utf-8') as f:
            json.dump(result, f, ensure_ascii=False, separators=(',', ':'))
        os.replace(temp, path)
    finally:
        if os.path.exists(temp): os.unlink(temp)
    print('Claude quota saved')

if __name__ == '__main__':
    try:
        main()
    except (ValueError, OSError, json.JSONDecodeError) as error:
        print('Claude quota export failed: ' + str(error), file=sys.stderr)
        sys.exit(1)
