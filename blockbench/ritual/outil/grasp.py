"""The hand that comes out of the rift of the ritual and carries off whoever called (asked by the team, 2 January 2027): writes blockbench/ritual/rift_grasp.bbmodel.

One arm of the Creature of host.py, longer, stretched towards -z from the origin. One clip, `grasp`, on the clock of the capture (ritual/RitualRiftEntity): it opens,
turns on its side, closes around the body, then the elbow folds as it leaves. What moves the whole arm is in the game: the distance changes every time."""
from pathlib import Path
from host import *
L=57  # each half of the arm
def model():
    m=Model("rift_grasp",512); r=m.bone("root"); a=m.bone("arm",(0,0,0),(0,0,0),r); b=m.bone("forearm",(0,0,-L),(0,0,0),a); h=m.bone("hand",(0,0,-2*L),(0,0,0),b)
    # short pieces: those still behind the rift are left out one by one
    for bone,z0,w0,w1 in((a,0,7.5,6),(b,-L,6,4)):
        n=7
        for i in range(n):
            w=w0+(w1-w0)*i/(n-1)+(.5 if i%2 else 0); m.cube(bone,(-w,-w*.9,z0-(i+1)*L/n-.6),(w,w*.9,z0-i*L/n+.3),FLESH[:5] if bone is a else FLESH,seed=60+i,scale=6)
    for j in range(5): m.cube(b,(-1,4.4,-L-9-j*10),(1,9.5-j*.8,-L-3-j*10),BONE,seed=j)
    hand(m,h,"right",-1)
    for b in m.bones: b["pivot"]=[float(v) for v in b["pivot"]]
    return m
def clips():
    out={}
    def key(b,ch,t,v): out.setdefault(b,{}).setdefault(ch,[]).append((t,tuple(float(x) for x in v)))
    # time, curl of the fingers, roll of the hand, fold of the elbow
    rows=[(0,(70,0,26)),(.35,(60,0,24)),(.9,(-6,10,12)),(1.45,(-9,35,9)),(1.9,(-12,82,13)),(2.1,(-4,90,3)),(2.25,(66,90,2)),(2.4,(74,90,3)),(2.8,(71,90,5)),(3.9,(76,90,34)),(4.2,(76,90,34))]
    for i in range(43):
        t=i*.1; c,roll,fold=smooth(rows,t); fold+=1.5*math.sin(t*2.3)
        # both halves are as long: the hand stays on the axis, and the shoulder moves so that it does not go back
        key("arm","rotation",t,(0,fold,0)); key("forearm","rotation",t,(0,-2*fold,0)); key("hand","rotation",t,(0,fold,roll)); key("root","position",t,(0,0,-2*L*(1-math.cos(math.radians(fold)))))
    for t,(c,_,_) in rows:
        for j in range(4):
            lag=.03*j if t<2 or t>2.3 else .015*j
            for suffix,g in(("",.72),("b",1.05),("c",.85)): key(f"finger_right_{j+1}{suffix}","rotation",t+lag,(-c*g,0,0))
        key("thumb_right","rotation",t,(-c*.5,0,0)); key("thumb_rightb","rotation",t,(-c*.7,0,0))
    return {"grasp":(4.2,False,out)}
if __name__=="__main__":
    save(model(),Path(__file__).resolve().parents[1]/"rift_grasp.bbmodel",clips()); print("ok")
