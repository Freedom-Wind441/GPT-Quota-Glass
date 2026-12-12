"""Host protocol uses Python's real SQLite engine. Not an Android SQLite/OEM test."""
import json,sqlite3,sys
db=sqlite3.connect(sys.argv[1],isolation_level=None)
for line in sys.stdin:
    try:
        request=json.loads(line)
        if request.get('close'):
            db.close(); print(json.dumps({'rows':[]}),flush=True); break
        cursor=db.execute(request['sql'],request.get('args',[]))
        print(json.dumps({'rows':cursor.fetchall(),'rowid':cursor.lastrowid}),flush=True)
    except Exception as e:
        print(json.dumps({'error':str(e)}),flush=True)
