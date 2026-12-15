import json,glob,os,warnings
warnings.filterwarnings("ignore")
import cv2,numpy as np
pages=json.load(open('pages.json'))
os.makedirs('lines',exist_ok=True); os.makedirs('overlay',exist_ok=True)
meta=[]
for k,(fn,name,pg) in enumerate(pages):
    im=cv2.imread(fn); b,g,r=[im[...,i].astype(int) for i in range(3)]
    mask=((r>140)&(g<110)&(b<110)).astype(np.uint8)*255
    merged=cv2.dilate(mask,cv2.getStructuringElement(cv2.MORPH_RECT,(70,18)))
    n,lab,st,_=cv2.connectedComponentsWithStats(merged)
    ov=im.copy(); idx=0
    for i in sorted(range(1,n),key=lambda i:(st[i,1]//60,st[i,0])):
        x,y,w,h,a=st[i]
        ink=(mask[y:y+h,x:x+w]>0).sum()
        if h<28 or w<70 or ink<250 or h>230: continue   # specks, long arrows/circles
        crop=im[max(0,y-8):y+h+8,max(0,x-8):x+w+8].copy()
        m=mask[max(0,y-8):y+h+8,max(0,x-8):x+w+8]>0
        out=np.full(crop.shape,255,np.uint8); out[m]=(0,0,0)
        out=cv2.dilate(out,np.ones((3,3),np.uint8)) if False else out
        fnl=f'lines/p{k:02d}_{idx:02d}.png'; cv2.imwrite(fnl,out)
        meta.append(dict(file=fnl,page=k,pdf=name,pdfpage=pg,w=int(w),h=int(h)))
        cv2.rectangle(ov,(x,y),(x+w,y+h),(0,160,0),3); idx+=1
    cv2.imwrite(f'overlay/p{k:02d}.png',cv2.resize(ov,None,fx=.5,fy=.5))
json.dump(meta,open('lines.json','w'))
print(len(meta),'line crops from',len(pages),'pages')
