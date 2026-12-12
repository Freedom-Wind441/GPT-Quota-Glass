from pathlib import Path
s=Path('src/com/shwan/quotaglass/Backup.java').read_text(encoding="utf-8")
v=Path('src/com/shwan/quotaglass/Vault.java').read_text(encoding="utf-8")
assert 'Vault.save(a,token)' in s and 'clearAccount' not in s
assert 'putString("session",v).apply()' in v and 'clearAccount' not in v
print('CONFIRMED STATIC: restore replaces session without removing v/t/s/r/d cache or low latches. Runtime reproduction still required.')
