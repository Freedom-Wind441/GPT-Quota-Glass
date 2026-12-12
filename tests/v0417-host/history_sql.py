"""Compare the literal SQL from both releases in real host SQLite. No device latency claim."""
from pathlib import Path
import json, re, sqlite3, random, time, statistics
root=Path(__file__).resolve().parents[2]
def sql(path):
    text=path.read_text(encoding="utf-8").split('String sql =',1)[1].split(';',1)[0]
    return ''.join(json.loads(x) for x in re.findall(r'"(?:\\.|[^"\\])*"',text))
old=sql(root/'build/v0417-baseline-source/src/com/shwan/quotaglass/QuotaHistoryStore.java')
new=sql(root/'src/com/shwan/quotaglass/QuotaHistoryStore.java')
ids=['openai:codex:primary','openai:codex:secondary']
db=sqlite3.connect(':memory:')
db.executescript('CREATE TABLE observations(period TEXT NOT NULL,at INTEGER NOT NULL,reset_at INTEGER NOT NULL,duration INTEGER NOT NULL,remaining REAL,source TEXT NOT NULL,UNIQUE(period,at) ON CONFLICT REPLACE);CREATE INDEX history_time ON observations(at);')
def query(q,cut):
    binds=(cut,*[v for id in ids for v in (id,cut)]) if 'UNION ALL' in q else (cut,cut,cut)
    return [r[:6] for r in db.execute(q,binds)]
rng=random.Random(417);checks=0
for n in [0,1,2,5,100,3000]:
    db.execute('DELETE FROM observations')
    db.executemany('INSERT INTO observations VALUES(?,?,?,?,?,?)',[(rng.choice(ids),rng.randrange(-10,200),500,18000,None if i%7==0 else rng.random(),'ACCOUNT_API') for i in range(n)])
    for cut in [-100,-10,0,1,50,199,200,999]:
        assert query(old,cut)==query(new,cut),(n,cut)
        checks+=1
db.execute('DELETE FROM observations')
db.executemany('INSERT INTO observations VALUES(?,?,?,?,?,?)',[(ids[i%2],i*60000,18000000,18000,.5,'ACCOUNT_API') for i in range(200000)])
cut=200000*60000-7*86400000
a=query(old,cut);b=query(new,cut);assert a==b;checks+=1
timings={}
for name,q in [('before',old),('after',new)]:
    samples=[]
    for _ in range(5):
        start=time.perf_counter();query(q,cut);samples.append(time.perf_counter()-start)
    timings[name]={'median_seconds':statistics.median(samples),'samples_seconds':samples}
result={'checks':checks,'records':200000,'returned_rows':len(b),'timings':timings,'scope':'Host CPython sqlite3; production SQL literals; not Android/OEM benchmark'}
print(json.dumps(result,indent=2))
