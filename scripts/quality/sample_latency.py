"""Bounded latency sample; does not replace UI rendering or real-user acceptance."""
import argparse, concurrent.futures, json, math, os, time, urllib.request
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('--base-url',required=True);p.add_argument('--path',action='append',required=True);p.add_argument('--samples',type=int,default=20);p.add_argument('--concurrency',type=int,default=1);p.add_argument('--environment',required=True);p.add_argument('--output',type=Path,required=True);a=p.parse_args()
if not 1<=a.samples<=100 or not 1<=a.concurrency<=5:p.error('Bounded sample allows 1..100 requests per route and 1..5 concurrent requests')
token=os.environ.get('UNILINK_TEST_TOKEN','')
def fetch(path):
    start=time.perf_counter();req=urllib.request.Request(a.base_url.rstrip('/')+'/'+path.lstrip('/'),headers={'Authorization':'Bearer '+token});
    with urllib.request.urlopen(req,timeout=10) as response:
        body=json.load(response)
        if body.get('code')!=0:raise RuntimeError('Business request failed')
    return (time.perf_counter()-start)*1000
rows=[]
for path in a.path:
    with concurrent.futures.ThreadPoolExecutor(max_workers=a.concurrency) as pool:values=sorted(pool.map(fetch,[path]*a.samples))
    rows.append({'path':path,'samples':len(values),'p95_api_ms':round(values[math.ceil(.95*len(values))-1],2),'max_api_ms':round(max(values),2)})
result={'environment':a.environment,'concurrency':a.concurrency,'api_only':True,'routes':rows};a.output.parent.mkdir(parents=True,exist_ok=True);a.output.write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8');print(json.dumps(result,ensure_ascii=False))
