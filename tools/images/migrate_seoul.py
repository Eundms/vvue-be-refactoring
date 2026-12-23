"""Seoul admin utility. See migrate_seoul.md before use."""
import sys,subprocess,json,base64,os,tempfile,re
from pathlib import Path
import boto3
from botocore.config import Config
def kube(kind,name):
 return json.loads(subprocess.check_output(['sudo','-n','k3s','kubectl','-n','vvue','get',kind,name,'-o','json']))
def key(name,k):
 return base64.b64decode(kube('secret',name)['data'][k])
b=kube('configmap','vvue-photos')['data']['BUCKET_NAME']
ip=kube('svc','photos')['spec']['clusterIP']
s=boto3.client('s3',endpoint_url='http://'+ip+':8333',aws_access_key_id=key('vvue-photos','AWS_ACCESS_KEY_ID').decode(),aws_secret_access_key=key('vvue-photos','AWS_SECRET_ACCESS_KEY').decode(),region_name='us-east-1',config=Config(signature_version='s3v4',s3={'addressing_style':'path'},retries={'max_attempts':1}))
def inventory():
 return {o['Key']:o for p in s.get_paginator('list_objects_v2').paginate(Bucket=b) for o in p.get('Contents',[])}
# Run on the Seoul node over SSH. Only encrypted backup streams may leave it.
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from hashlib import sha256

def require(condition):
    if not condition:
        raise RuntimeError("photo migration precondition failed")

def fetch(k):
    obj=s.get_object(Bucket=b,Key=k)
    with obj['Body'] as stream:
        require(0 < obj['ContentLength'] <= 50*1024**2+36)
        data=stream.read()
    require(len(data)==obj['ContentLength'])
    return obj,data

magic=b'VVUEENC1'
def valid(data):
    return data.startswith((b'\xff\xd8\xff',b'\x89PNG\r\n\x1a\n',b'GIF87a',b'GIF89a')) or (
        data.startswith(b'RIFF') and data[8:12]==b'WEBP') or data[4:12] in (b'ftypavif',b'ftypavis')

def decode(k,data):
    if data.startswith(magic):
        data=aes.decrypt(data[8:20],data[20:],k.encode())
    require(len(data)<=50*1024**2 and valid(data))
    return data

def build(k,raw):
    nonce=os.urandom(12)
    blob=magic+nonce+aes.encrypt(nonce,raw,k.encode())
    require(decode(k,blob)==raw)
    return blob

def put(k,blob,obj):
    def match(request,**kwargs):
        request.headers['If-Match']=obj['ETag']
    event='before-sign.s3.PutObject'
    s.meta.events.register(event,match)
    try:
        headers={h:obj[h] for h in ('ContentType','Metadata','ContentDisposition','CacheControl','ContentLanguage','Expires') if h in obj}
        require(not obj.get('ContentEncoding'))
        s.put_object(Bucket=b,Key=k,Body=blob,**headers)
    finally:
        s.meta.events.unregister(event,match)

mode=sys.argv[1]
require(mode in ('backup','restore-test','apply','audit'))
secret=base64.b64decode(key('vvue-photo-key','key'),validate=True)
require(len(secret)==32)
aes=AESGCM(secret)
items=inventory()
require(items and all(k.startswith('image/') for k in items))
def inspect(k):
    obj,data=fetch(k)
    require(obj['ContentType'] in ('image/jpeg','image/png','image/webp','image/gif','image/avif'))
    return obj,data,decode(k,data)
if mode in ('backup','audit'):
    encrypted=0
    for k in sorted(items):
        obj,data,raw=inspect(k)
        encrypted+=int(data.startswith(magic))
        if mode=='backup':
            stored=data if data.startswith(magic) else build(k,raw)
            print(json.dumps([k,obj['ETag'],sha256(raw).hexdigest(),base64.b64encode(stored).decode(),obj['ContentType']]))
    print('objects',len(items),'encrypted',encrypted,file=sys.stderr)
    if mode=='audit':
        require(encrypted==len(items))
else:
    # Verify the complete authenticated archive and live inventory before any write.
    batch={}
    for line in sys.stdin.buffer:
        k,etag,digest,encoded,mime=json.loads(line)
        require(k not in batch and k in items)
        blob=base64.b64decode(encoded,validate=True)
        require(blob.startswith(magic) and sha256(decode(k,blob)).hexdigest()==digest)
        batch[k]=(etag,digest,blob,mime)
    if mode=='restore-test':
        # Recreate each encrypted file in a new empty directory using only the backup.
        with tempfile.TemporaryDirectory() as d:
            for i,(k,(_,digest,blob,_)) in enumerate(batch.items()):
                dest=Path(d)/str(i)
                dest.write_bytes(blob)
                require(sha256(decode(k,dest.read_bytes())).hexdigest()==digest)
        print('isolated restore',len(batch),flush=True)
    require(set(batch)==set(items))
    def checked(k):
        etag,digest,blob,mime=batch[k]
        obj,data,raw=inspect(k)
        require(obj['ContentType']==mime and sha256(raw).hexdigest()==digest)
        require(obj['ETag']==etag or data==blob)
        return obj,data
    for k in batch: checked(k)
    print('restored and compared',len(batch),flush=True)
    if mode=='apply':
        dep=kube('deployment','vvue-be')
        container=dep['spec']['template']['spec']['containers'][0]
        require(container['name']=='vvue-be' and re.fullmatch('sha256:[a-f0-9]{64}',sys.argv[2]))
        require(container['image'].endswith('@'+sys.argv[2]))
        require(dep['status']['observedGeneration']>=dep['metadata']['generation'])
        require(dep['spec']['replicas']>0)
        env=container['env']
        require(any(e['name']=='VVUE_PHOTO_KEY' and e.get('valueFrom',{}).get('secretKeyRef')==
                    {'name':'vvue-photo-key','key':'key'} for e in env))
        require(any(e['name']=='VVUE_PHOTO_MODE' and e.get('value')=='write' for e in env))
        require(all(dep['status'].get(n)==dep['spec']['replicas'] for n in ['updatedReplicas','readyReplicas','availableReplicas','replicas']))
        changed=0
        for k,(_,_,blob,_) in batch.items():
            obj,data=checked(k)
            if data!=blob:
                put(k,blob,obj)
                require(checked(k)[1]==blob)
                changed+=1
        print('encrypted and read back',changed)
