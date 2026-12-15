import sys,glob,warnings,json
warnings.filterwarnings("ignore")
import pymupdf,numpy as np
rows=[]
for f in sorted(glob.glob('test-pdfs/**/*.pdf',recursive=True)):
    try: d=pymupdf.open(f)
    except Exception as e: continue
    for i,p in enumerate(d):
        if i>400: break
        nimg=len(p.get_images()); txt=len(p.get_text().strip())
        if nimg==0: continue
        pm=p.get_pixmap(dpi=50,alpha=False)
        a=np.frombuffer(pm.samples,dtype=np.uint8).reshape(pm.h,pm.w,3).astype(int)
        r,g,b=a[...,0],a[...,1],a[...,2]
        red=((r>150)&(g<90)&(b<90)).sum()
        blue=((b>150)&(r<90)&(g<120)).sum()
        rows.append((f,i,nimg,txt,int(red),int(blue)))
json.dump(rows,open(sys.argv[1],'w'))
print(len(rows))
