import json,time,warnings,torch
warnings.filterwarnings("ignore")
from PIL import Image
from transformers import TrOCRProcessor, VisionEncoderDecoderModel
t=time.time()
proc=TrOCRProcessor.from_pretrained('microsoft/trocr-base-handwritten')
model=VisionEncoderDecoderModel.from_pretrained('microsoft/trocr-base-handwritten').eval()
print('load s',round(time.time()-t,1),flush=True)
torch.set_num_threads(4)
meta=json.load(open('lines.json'))
tt=[]
for m in meta:
    im=Image.open(m['file']).convert('RGB')
    t=time.time()
    with torch.no_grad():
        px=proc(images=im,return_tensors='pt').pixel_values
        ids=model.generate(px,max_new_tokens=48,num_beams=1)
    m['text']=proc.batch_decode(ids,skip_special_tokens=True)[0]
    m['sec']=round(time.time()-t,2); tt.append(m['sec'])
json.dump(meta,open('trocr.json','w'),indent=1)
print('lines',len(tt),'mean s/line',round(sum(tt)/len(tt),2),'total s',round(sum(tt),1))
