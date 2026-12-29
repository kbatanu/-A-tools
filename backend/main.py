import os, tempfile
import numpy as np
import librosa
from fastapi import FastAPI, File, HTTPException, UploadFile
from fastapi.middleware.cors import CORSMiddleware

app = FastAPI(title='A-tools Chord Analysis API', version='1.0.0')
app.add_middleware(CORSMiddleware, allow_origins=['*'], allow_methods=['*'], allow_headers=['*'])
MAX_BYTES = 30 * 1024 * 1024
NOTES = ['C','C#','D','D#','E','F','F#','G','G#','A','A#','B']
QUALITIES = {'':[0,4,7], 'm':[0,3,7], 'dim':[0,3,6], 'aug':[0,4,8], 'sus2':[0,2,7], 'sus4':[0,5,7], '7':[0,4,7,10], 'maj7':[0,4,7,11], 'm7':[0,3,7,10]}
MAJOR=np.array([6.35,2.23,3.48,2.33,4.38,4.09,2.52,5.19,2.39,3.66,2.29,2.88])
MINOR=np.array([6.33,2.68,3.52,5.38,2.60,3.53,2.54,4.75,3.98,2.69,3.34,3.17])
TEMPLATES=[]
for root in range(12):
    for suffix, intervals in QUALITIES.items():
        v=np.zeros(12)
        for i in intervals: v[(root+i)%12]=1
        TEMPLATES.append((NOTES[root]+suffix,v/(np.linalg.norm(v)+1e-9)))

def analyze(path):
    y,sr=librosa.load(path,sr=22050,mono=True)
    if len(y)<sr*2: raise ValueError('Audio must be at least 2 seconds.')
    chroma=librosa.feature.chroma_cqt(y=y,sr=sr,hop_length=1024)
    kernel=np.ones(5)/5
    smooth=np.apply_along_axis(lambda x: np.convolve(x,kernel,mode='same'),1,chroma)
    matrix=np.stack([v for _,v in TEMPLATES])
    norm=smooth/(np.linalg.norm(smooth,axis=0,keepdims=True)+1e-9)
    scores=matrix@norm
    best=np.argmax(scores,axis=0)
    times=librosa.frames_to_time(np.arange(chroma.shape[1]),sr=sr,hop_length=1024)
    events=[]; start=0
    for i in range(1,len(best)+1):
        if i==len(best) or best[i]!=best[start]:
            symbol=TEMPLATES[int(best[start])][0]
            confidence=float(np.mean(np.max(scores[:,start:i],axis=0)))
            t0=float(times[start]); t1=float(times[min(i-1,len(times)-1)]+1024/sr)
            if t1-t0>=0.35:
                if events and events[-1]['symbol']==symbol: events[-1]['endSeconds']=round(t1,2)
                else: events.append({'startSeconds':round(t0,2),'endSeconds':round(t1,2),'symbol':symbol,'confidence':round(confidence,3)})
            start=i
    profile=np.sum(chroma,axis=1); key='C major'; top=-1e9
    for mode,weights in [('major',MAJOR),('minor',MINOR)]:
        for root in range(12):
            score=float(np.dot(profile,np.roll(weights,root)))
            if score>top: top=score; key=f'{NOTES[root]} {mode}'
    return {'apiVersion':'1','durationSeconds':round(len(y)/sr,2),'key':{'name':key},'chords':events[:500],'analysisEngine':'A-tools chroma-template baseline','disclaimer':'Automated chord estimates may be uncertain; verify by ear.'}

@app.get('/health')
def health(): return {'status':'ok','service':'A-tools Chord Analysis API','version':'1.0.0'}

@app.post('/analyze')
async def analyze_audio(file: UploadFile=File(...)):
    name=(file.filename or 'audio').lower()
    if not name.endswith(('.wav','.mp3','.m4a','.flac','.ogg','.aac')): raise HTTPException(415,'Unsupported audio format.')
    data=await file.read()
    if not data: raise HTTPException(400,'Empty audio upload.')
    if len(data)>MAX_BYTES: raise HTTPException(413,'Audio exceeds 30 MB limit.')
    path=None
    try:
        with tempfile.NamedTemporaryFile(delete=False,suffix=os.path.splitext(name)[1]) as tmp: tmp.write(data); path=tmp.name
        return analyze(path)
    except ValueError as e: raise HTTPException(422,str(e))
    except Exception as e: raise HTTPException(422,'Could not analyze audio: '+str(e)[:160])
    finally:
        if path and os.path.exists(path): os.remove(path)
