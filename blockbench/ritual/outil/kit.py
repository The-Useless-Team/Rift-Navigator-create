"""Free-format Blockbench model kit: bones, cubes, one painted face per cube side, glow sheet."""
import base64, io, json, math, uuid
import numpy as np
from PIL import Image
SIDES=("north","east","south","west","up","down")
def hexes(s): return [tuple(int(h[i:i+2],16) for i in (0,2,4)) for h in s.split()]
def noise(x,y,z,s):
    """Smooth value noise, patches of a few pixels."""
    def f(a,b,c):
        h=(a*374761393+b*668265263+c*2147483647+s*974711)&0xffffffff; h=((h^(h>>13))*1274126177)&0xffffffff; return ((h^(h>>16))&0xffff)/65535
    x0,y0,z0=math.floor(x),math.floor(y),math.floor(z); u,v,w=x-x0,y-y0,z-z0; t=0
    for i in (0,1):
        for j in (0,1):
            for k in (0,1): t+=f(x0+i,y0+j,z0+k)*(u if i else 1-u)*(v if j else 1-v)*(w if k else 1-w)
    return t
class Model:
    def __init__(s,name,size=128): s.name=name; s.size=size; s.bones=[]; s.sheet=Image.new("RGBA",(size,size)); s.glow=Image.new("RGBA",(size,size)); s.x=s.y=s.row=0
    def bone(s,name,pivot=(0,0,0),rot=(0,0,0),parent=None):
        b=dict(name=name,pivot=list(pivot),rot=list(rot),parent=parent,cubes=[]); s.bones.append(b); return b
    def place(s,w,h):
        if s.x+w>s.size: s.x=0; s.y+=s.row; s.row=0
        at=(s.x,s.y); s.x+=w; s.row=max(s.row,h)
        if s.y+h>s.size: raise SystemExit("sheet full "+s.name)
        return at
    def cube(s,bone,frm,to,ramp,rot=(0,0,0),origin=None,glow=None,seed=1,edge=True,deco=None,scale=4.5,skip=()):
        """ramp: dark to light (5 tones). glow: ramp drawn on the glow sheet too. deco(side,i,j,w,h)->color | ('glow',color) | None"""
        d=[to[i]-frm[i] for i in range(3)]; px=[max(1,math.ceil(v-1e-6)) for v in d]; faces={}
        for side in SIDES:
            if side in skip: continue
            w,h={"north":(0,1),"south":(0,1),"east":(2,1),"west":(2,1),"up":(0,2),"down":(0,2)}[side]; w,h=px[w],px[h]; u,v=s.place(w,h)
            for j in range(h):
                for i in range(w):
                    X,Y,Z={"north":(w-1-i,h-1-j,0),"south":(i,h-1-j,px[2]),"east":(px[0],h-1-j,w-1-i),"west":(0,h-1-j,i),"up":(i,px[1],j),"down":(i,0,h-1-j)}[side]
                    n=noise((X+frm[0])/scale,(Y+frm[1])/scale,(Z+frm[2])/scale,seed)
                    t=1.35+1.7*n
                    if side=="up": t+=.95
                    elif side=="down": t-=1.1
                    else: t+=.55-(1.1*j/max(1,h-1) if h>1 else 0)
                    if edge:
                        if side!="down" and j==0: t+=.8
                        if side not in("up","down") and j==h-1 and h>2: t-=.7
                        if side=="up" and (i==0 or j==h-1) and w>2: t+=.35
                    c=ramp[max(0,min(len(ramp)-1,int(t*(len(ramp)-1)/4+.5)))]
                    g=glow[max(0,min(len(glow)-1,int(t*(len(glow)-1)/4+.5)))] if glow else None
                    if deco:
                        r=deco(side,i,j,w,h)
                        if r is not None:
                            if r=="hole": continue
                            if r[0]=="glow": c=g=r[1]
                            else: c=r
                    s.sheet.putpixel((u+i,v+j),tuple(c)+(255,))
                    if g: s.glow.putpixel((u+i,v+j),tuple(g)+(255,))
            faces[side]=[u,v,u+w,v+h]
        bone["cubes"].append(dict(frm=list(frm),to=list(to),origin=list(origin or [(frm[i]+to[i])/2 for i in range(3)]),rot=list(rot),faces=faces))
    def block(s,path,pose={}):
        """Flattened block model for the preview renderer (rotations applied in a chain)."""
        el=[]
        for b in s.bones:
            chain=[];p=b
            while p:
                r=list(p["rot"]); mv=[0,0,0]
                if p["name"] in pose: r=[a+c for a,c in zip(r,pose[p["name"]].get("rot",(0,0,0)))]; mv=pose[p["name"]].get("pos",mv)
                chain.append((r,p["pivot"],mv,pose.get(p["name"],{}).get("size",(1,1,1)))); p=p["parent"]
            p=b; hide=False
            while p: hide=hide or min(pose.get(p["name"],{}).get("size",(1,1,1)))<.05; p=p["parent"]
            if hide: continue
            for c in b["cubes"]:
                ch=[{"r":c["rot"],"o":[c["origin"][0]+8,c["origin"][1],c["origin"][2]+8],"m":[0,0,0]}]+[{"r":r,"o":[o[0]+8,o[1],o[2]+8],"m":m,"s":z} for r,o,m,z in chain]
                base={"from":[c["frm"][0]+8,c["frm"][1],c["frm"][2]+8],"to":[c["to"][0]+8,c["to"][1],c["to"][2]+8],"chain":ch}
                el.append({**base,"faces":{k:{"uv":[v*16/s.size for v in f],"texture":"#b"} for k,f in c["faces"].items()}})
                gl={k:{"uv":[v*16/s.size for v in f],"texture":"#g"} for k,f in c["faces"].items() if s.glow.crop(f).getbbox()}
                if gl and not pose.get("dark"): el.append({**base,"from":[v-.02 for v in base["from"]],"to":[v+.02 for v in base["to"]],"faces":gl})
        json.dump({"textures":{"b":"therift:block/"+s.name,"g":"therift:block/"+s.name+"_glow"},"elements":el},open(path,"w"))

NS=uuid.UUID("5b1c6c1e-7d0a-4a52-9c40-2f0f6f5d9a10")
def uid(*a): return str(uuid.uuid5(NS,"/".join(map(str,a))))
def sample(row,t,rest=(0,0,0)):
    """Same rule as client/BlockClips: Catmull-Rom between the keys, held before and after."""
    if not row: return tuple(rest)
    n=0
    while n<len(row) and row[n][0]<=t: n+=1
    if n in(0,len(row)): return tuple(row[min(n,len(row)-1)][1])
    a,b=row[n-1],row[n]; p=row[max(0,n-2)][1]; q=row[min(len(row)-1,n+1)][1]; f=(t-a[0])/(b[0]-a[0])
    return tuple(.5*(2*B+(C-A)*f+(2*A-5*B+4*C-D)*f*f+(3*B-A-3*C+D)*f*f*f) for A,B,C,D in zip(p,a[1],b[1],q))
def pose(clips,name,t):
    """Pose of a clip for Model.block."""
    out={}
    for bone,ch in clips[name][2].items():
        out[bone]=dict(rot=sample(ch.get("rotation"),t),pos=sample(ch.get("position"),t),size=sample(ch.get("scale"),t,(1,1,1)))
    return out
def save(m,path,clips):
    """Blockbench 5 free-format file; clips: {name: (length, loop, {bone: {channel: [(time, (x, y, z))]}})}."""
    png=lambda im:(lambda b:(im.save(b,"PNG"),"data:image/png;base64,"+base64.b64encode(b.getvalue()).decode())[1])(io.BytesIO())
    els,groups,nodes,top=[],[],{},[]
    for b in m.bones:
        g=uid(m.name,b["name"]); kids=[]
        for i,c in enumerate(b["cubes"]):
            u=uid(m.name,b["name"],i); kids.append(u)
            els.append({"name":b["name"],"box_uv":False,"rescale":False,"locked":False,"light_emission":0,"render_order":"default","allow_mirror_modeling":True,"from":c["frm"],"to":c["to"],"autouv":0,"color":0,
                "origin":c["origin"],"rotation":c["rot"],"faces":{s:{"uv":c["faces"][s],"texture":0} if s in c["faces"] else {"uv":[0,0,0,0],"texture":None} for s in SIDES},"type":"cube","uuid":u})
        groups.append({"name":b["name"],"uuid":g,"export":True,"locked":False,"scope":0,"selected":False,"visibility":True,"origin":b["pivot"],"rotation":b["rot"],"color":0,"children":[],"reset":False,"shade":True,"mirror_uv":False,"autouv":0,"isOpen":True})
        nodes[b["name"]]={"uuid":g,"isOpen":False,"children":kids}; (nodes[b["parent"]["name"]]["children"] if b["parent"] else top).append(nodes[b["name"]])
    anims=[]
    for name,(length,loop,bones) in clips.items():
        an={}
        for bone,ch in bones.items():
            an[uid(m.name,bone)]={"name":bone,"type":"bone","rotation_global":False,"quaternion_interpolation":False,"keyframes":[{"channel":k,"data_points":[dict(zip("xyz",(str(round(v,3)) for v in val)))],
                "uuid":uid(m.name,name,bone,k,t),"time":round(t,3),"color":-1,"interpolation":"catmullrom"} for k,row in ch.items() for t,val in row]}
        anims.append({"uuid":uid(m.name,"clip",name),"name":f"animation.{m.name}.{name}","loop":"loop" if loop else "hold","override":False,"length":length,"snapping":20,"selected":False,"group_name":"","scope":0,"anim_time_update":"","blend_weight":"","start_delay":"","loop_delay":"","animators":an})
    tx=[{"name":m.name+s+".png","folder":"entity","namespace":"therift","id":str(i),"width":m.size,"height":m.size,"uv_width":m.size,"uv_height":m.size,"particle":i==0,"visible":True,"internal":True,"saved":False,"uuid":uid(m.name,"tex",i),"source":png(im)} for i,(s,im) in enumerate((("",m.sheet),("_glow",m.glow)))]
    json.dump({"meta":{"format_version":"5.0","model_format":"free","box_uv":False},"name":m.name,"model_identifier":"","visible_box":[1,1,0],"resolution":{"width":m.size,"height":m.size},"elements":els,"groups":groups,"outliner":top,"textures":tx,"animations":anims},open(path,"w"),separators=(",",":"))
