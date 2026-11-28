"""Portable MySQL backup / isolated restore. Credentials come only from environment."""
import argparse, json, os, re, subprocess, time
from pathlib import Path

def main():
    p=argparse.ArgumentParser()
    p.add_argument('operation',choices=['backup','restore'])
    p.add_argument('--file',required=True,type=Path)
    p.add_argument('--database',required=True)
    args=p.parse_args()
    if not re.fullmatch(r'[A-Za-z0-9_]+',args.database):p.error('Invalid database identifier')
    env=os.environ.copy();env['MYSQL_PWD']=env.get('DB_PASSWORD','')
    common=['--host='+env.get('DB_HOST','127.0.0.1'),'--port='+env.get('DB_PORT','3306'),'--user='+env.get('DB_USERNAME','root'),'--default-character-set=utf8mb4']
    mysql=env.get('MYSQL_BIN','mysql');dump=env.get('MYSQLDUMP_BIN','mysqldump')
    def query(sql):return subprocess.check_output([mysql,*common,'--batch','--skip-column-names','-e',sql],env=env,text=True).strip()
    started=time.monotonic()
    if args.operation=='backup':
        if args.file.exists():p.error('Refusing to overwrite an existing backup')
        args.file.parent.mkdir(parents=True,exist_ok=True)
        subprocess.run([dump,*common,'--single-transaction','--routines','--triggers','--no-tablespaces','--result-file='+str(args.file.resolve()),args.database],env=env,check=True)
        result={'operation':'backup','database':args.database,'bytes':args.file.stat().st_size}
    else:
        if not re.fullmatch(r'unilink_restore_[A-Za-z0-9_]+',args.database):p.error('Restore target must start with unilink_restore_')
        if not args.file.is_file():p.error('Backup file not found')
        # CREATE without IF NOT EXISTS intentionally refuses an existing database.
        query('CREATE DATABASE `'+args.database+'` CHARACTER SET utf8mb4')
        with args.file.open('rb') as data:subprocess.run([mysql,*common,args.database],stdin=data,env=env,check=True)
        prefix='USE `'+args.database+'`; '
        mismatch=query(prefix+"SELECT COUNT(*) FROM post p WHERE p.type IN ('buddy','reunion') AND p.joined_count != (SELECT COUNT(*) FROM post_member m WHERE m.school_id=p.school_id AND m.post_id=p.id AND m.state='joined')")
        orphan=query(prefix+"SELECT COUNT(*) FROM post_member m LEFT JOIN post p ON p.id=m.post_id AND p.school_id=m.school_id WHERE p.id IS NULL")
        slots=query(prefix+"SELECT COUNT(*) FROM team_gap g WHERE g.filled+g.reserved>g.count OR g.reserved != (SELECT COUNT(*) FROM team_application a WHERE a.school_id=g.school_id AND a.gap_id=g.id AND a.status='invited')")
        result={'operation':'restore','database':args.database,'membership_mismatches':int(mismatch),'orphan_members':int(orphan),'invalid_role_slots':int(slots),'source_backup':str(args.file.resolve())}
        if any(result[k] for k in ['membership_mismatches','orphan_members','invalid_role_slots']):raise RuntimeError('Restore consistency checks failed: '+json.dumps(result))
    result['elapsed_seconds']=round(time.monotonic()-started,3)
    report=args.file.with_suffix(args.file.suffix+'.'+args.operation+'.json');report.write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8');print(json.dumps(result,ensure_ascii=False))

if __name__=='__main__':main()
