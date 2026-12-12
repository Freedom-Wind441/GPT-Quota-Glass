import sqlite3,sys
db=sqlite3.connect(sys.argv[1])
now=int(sys.argv[2])
owner=sys.argv[3]
db.executemany('INSERT INTO observations(account_key,period,at,reset_at,duration,remaining,source) VALUES (?,?,?,?,?,?,?)',
              ((owner,'openai:codex:primary',now-i,now+18000000,18000,.5,'ACCOUNT_API') for i in range(200003)))
db.commit()
db.close()
