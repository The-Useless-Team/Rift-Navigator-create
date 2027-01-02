"""The Rift Creature leaning out of its rift to greet those who knocked (asked by the team, 2 January 2027): writes blockbench/ritual/rift_host.bbmodel.

Only what comes through the rift exists: an eye in its flesh and two hands. Four pixels make one block once in the game (client/RiftHostRenderer);
y = 0 and z = 0 are the middle and the plane of the rift, which is 104 x 168 px; the Creature looks towards -z. One clip, `welcome`, on the clock of the scene."""
import random
from pathlib import Path
import numpy as np
from kit import *
FLESH=hexes("0d0714 170b22 211130 2f1a43 3e2357 55317a"); DEEP=hexes("08040d 0c0613 120a1c 190e26 211130"); CLAW=hexes("4a2f5c 7d5590 b184bd e39ccb ffd9f2")
LID=hexes("3e2357 5c3574 7d4a86 9c5a8c b972a0"); RIFT=hexes("6a2fc0 8f4cf0 b46cff dba6ff ffffff"); WHITE=(210,205,216); VOID=(11,6,18); BONE=hexes("6b5a78 8e7c98 b3a2b8 d2c4d4 efe4ee")
SIDE={"left":1,"right":-1}
def rot(r):
    x,y,z=np.radians(r); cx,sx,cy,sy,cz,sz=np.cos(x),np.sin(x),np.cos(y),np.sin(y),np.cos(z),np.sin(z)
    return np.array([[cz,-sz,0],[sz,cz,0],[0,0,1]])@np.array([[cy,0,sy],[0,1,0],[-sy,0,cy]])@np.array([[1,0,0],[0,cx,-sx],[0,sx,cx]])
def euler(M):
    return np.degrees([math.atan2(M[2,1],M[2,2]),math.asin(max(-1,min(1,-M[2,0]))),math.atan2(M[1,0],M[0,0])])
UP,FORE=46,50
SHOULDER={s:np.array([k*17.,-14.,30.]) for s,k in SIDE.items()}
def frame(d,up):
    """Axes of a bone that goes along -z in the model, turned towards d."""
    z=-d/np.linalg.norm(d); x=np.cross(up,z); x/=np.linalg.norm(x); return np.stack([x,np.cross(z,x),z],1)
def arm(side,wrist,palm,elbow):
    """Two segments to `wrist`, elbow towards `elbow`; palm: world rotation of the hand. Returns the three local rotations."""
    S=SHOULDER[side]; d=np.array(wrist,float)-S; L=min(np.linalg.norm(d),UP+FORE-.5); d/=np.linalg.norm(d)
    a=(UP*UP-FORE*FORE+L*L)/(2*L); h=math.sqrt(max(0,UP*UP-a*a)); e=np.array(elbow,float); e-=d*np.dot(e,d); e/=np.linalg.norm(e)
    E=S+d*a+e*h; W=S+d*L; up=np.array([0,1.,0.1])
    A=frame(E-S,up); B=frame(W-E,up); H=rot(palm); return euler(A),euler(A.T@B),euler(B.T@H)
def hand(m,h,s,k):
    """Palm, four fingers and a thumb on the bone h; k: 1 left, -1 right."""
    W=np.array(h["pivot"])
    # palm flat (thin in y), fingers towards -z, thumb on the inner side
    m.cube(h,W+(-7,-2.5,-13),W+(7,2.5,1),FLESH,seed=63,scale=5)
    for j,(x,l) in enumerate(((-5.4,.9),(-1.8,1.08),(1.8,1.02),(5.4,.84))):
        P=W+(x,0,-12); q=m.bone(f"finger_{s}_{j+1}",P,(0,-x*1.6,0),h); L1,L2,L3=10*l,9*l,11*l
        m.cube(q,P+(-1.9,-1.9,-L1),P+(1.9,1.9,1),FLESH,seed=64+j); m.cube(q,P+(-2.2,-2.2,-L1-1.2),P+(2.2,2.2,-L1+1.4),FLESH[2:],seed=70)
        P2=P+(0,0,-L1); q2=m.bone(f"finger_{s}_{j+1}b",P2,(0,0,0),q); m.cube(q2,P2+(-1.6,-1.6,-L2),P2+(1.6,1.6,0),FLESH,seed=65+j)
        P3=P2+(0,0,-L2); q3=m.bone(f"finger_{s}_{j+1}c",P3,(0,0,0),q2); m.cube(q3,P3+(-1.35,-1.35,-L3*.5),P3+(1.35,1.35,.5),CLAW,seed=66+j); m.cube(q3,P3+(-.7,-.7,-L3),P3+(.7,.7,-L3*.5),CLAW[2:],seed=67+j)
    P=W+(-k*6.5,0,-3); q=m.bone(f"thumb_{s}",P,(0,k*48,0),h); m.cube(q,P+(-2,-2,-10),P+(2,2,1),FLESH,seed=68)
    P2=P+(0,0,-10); q2=m.bone(f"thumb_{s}b",P2,(0,-k*14,0),q); m.cube(q2,P2+(-1.4,-1.4,-6),P2+(1.4,1.4,0),CLAW,seed=69); m.cube(q2,P2+(-.7,-.7,-11),P2+(.7,.7,-6),CLAW[2:],seed=69)
def model():
    m=Model("rift_host",1024); r=m.bone("root"); f=m.bone("face",(0,0,24),(0,0,0),r)
    # the mass: layers of flesh, smaller and smaller towards us; the rims disappear in the dark of the rift
    for i,(w,h,z0,z1) in enumerate(((31,44,8,22),(27,38,1,8),(21,29,-5,1))):
        ramp=(DEEP,FLESH[:5],FLESH)[i]
        for a,b in((1,.52),(.86,.74),(.66,.9),(.4,1)): m.cube(f,(-w*a,-h*b,z0),(w*a,h*b,z1-.02*(a*10)),ramp,seed=20+i,scale=7,skip=("south",))
    # folds that run around the eye
    for k,(x,y,w,a) in enumerate(((-15,21,15,38),(15,21,15,-38),(-18,-20,16,-34),(18,-20,16,34),(-25,2,13,86),(25,-3,13,92),(0,-27,14,0))):
        m.cube(f,(x-w/2,y-1.6,-7.5),(x+w/2,y+1.6,-4),FLESH,rot=(0,0,a),seed=31+k,scale=3)
    # crown of thorns above the brow
    R=random.Random(6)
    for k in range(7):
        a=(k-3)*17; l=12+6*(3-abs(k-3))/3; b=m.bone(f"thorn_{k+1}",((k-3)*6.4,31-abs(k-3)*3.4,-1),(-24,0,-a),f); x,y,z=b["pivot"]
        m.cube(b,(x-2,y-4,z-2),(x+2,y+l*.55,z+2),BONE[:4],seed=k); m.cube(b,(x-1.1,y+l*.55,z-1.1),(x+1.1,y+l,z+1.1),BONE[1:],seed=k+9)
    # the eye
    e=m.bone("eye",(0,0,-4),(0,0,0),f)
    def ball(side,i,j,w,h):
        x,y=i-w/2+.5,j-h/2+.5
        if side=="north":
            v=noise(i/3,j/3,0,77); edge=(x/17)**2+(y/13)**2
            if edge>1.05: return "hole"
            if edge>.97: return VOID
            if edge>.55 and v>.62 and (i*3+j)%5<2: return("glow",(168,92,150))
            return("glow",WHITE if edge<.8 else (168,158,182))
    m.cube(e,(-17,-13,-8),(17,13,-3),DEEP,deco=ball,seed=2)
    ir=m.bone("iris",(0,0,-4),(0,0,0),e)
    def iris(side,i,j,w,h):
        x,y=i-w/2+.5,j-h/2+.5; d=math.hypot(x,y)
        if d>8.6: return "hole"
        if side!="north": return VOID
        if abs(x)<1.6*(1-(y/7.5)**2)+.2 and abs(y)<7: return VOID
        ray=(math.atan2(y,x)*7/math.pi)%1
        return("glow",RIFT[0] if d>7.4 else RIFT[1 if ray<.5 else 2] if d>4.2 else RIFT[3 if ray<.55 else 2])
    m.cube(ir,(-8.5,-8.5,-9.2),(8.5,8.5,-8.2),DEEP,deco=iris,seed=3,skip=("south",))
    m.cube(ir,(3,3,-9.6),(5.5,5.5,-9.1),[(255,255,255)]*5,glow=[(255,255,255)]*5,skip=("south",))
    # lids: three steps each, lashes of claw
    for n,s in(("lid_up",1),("lid_down",-1)):
        b=m.bone(n,(0,s*14,-6),(0,0,0),e)
        for k,(w,t) in enumerate(((19,5),(16.5,9.5),(12.5,14.3))):
            y0,y1=sorted((s*15,s*(15-t))); m.cube(b,(-w,y0,-10.4-k*.5),(w,y1,-7.9),LID if s>0 else LID[:4],seed=40+k,scale=5)
        for k in range(-3,4): m.cube(b,(k*4-.7,min(s*(.9+abs(k)*1.1),s*(5+abs(k)*1.1)),-12.4),(k*4+.7,max(s*(.9+abs(k)*1.1),s*(5+abs(k)*1.1)),-10.9),CLAW,seed=k+50)
    for s,k in SIDE.items():
        S=SHOULDER[s]; a=m.bone("arm_"+s,S,(0,0,0),r); m.cube(a,S+(-6,-6,-UP-3),S+(6,6,4),FLESH[:5],seed=60,scale=6)
        E=S+(0,0,-UP); b=m.bone("forearm_"+s,E,(0,0,0),a); m.cube(b,E+(-5,-5,-FORE*.55),E+(5,5,4),FLESH,seed=61,scale=6); m.cube(b,E+(-4,-4,-FORE-1),E+(4,4,-FORE*.55),FLESH,seed=62,scale=6)
        for j in range(3): m.cube(b,E+(-1,4,-12-j*11),E+(1,8-j,-7-j*11),BONE,seed=j)
        W=E+(0,0,-FORE); h=m.bone("hand_"+s,W,(0,0,0),b)
        hand(m,h,s,k)
    for b in m.bones: b["pivot"]=[float(v) for v in b["pivot"]]
    return m
LENGTH=37
# it first throws its guest out of the rift; everything that follows waits for this
AFTER=5.6
def smooth(rows,t):
    """Eased passage from one line to the next: (time, values)."""
    for a,b in zip(rows,rows[1:]):
        if t<=b[0]:
            f=max(0,(t-a[0])/(b[0]-a[0])); f=f*f*(3-2*f); return tuple(x+(y-x)*f for x,y in zip(a[1],b[1]))
    return rows[-1][1]
# the throw, right hand: along a curve from the first line to the last, as fast as possible half way, when the fingers open (RELEASE of client/HostVoice)
SWING=(5.85,6.55,(20,52,-74))
def pose(s,t):
    a,b,via=SWING
    if s=="right" and a<t<b:
        f=(t-a)/(b-a); f=f*f*(3-2*f); A,B=smooth(ARMS[s],a),smooth(ARMS[s],b)
        return tuple((1-f)**2*p+2*f*(1-f)*c+f*f*q for p,c,q in zip(A,via,B))+tuple(p+(q-p)*f for p,q in zip(A[3:],B[3:]))
    return smooth(ARMS[s],t)
# hands: wrist, rotation of the palm, elbow side, curl of the fingers; x and the y, z rotations are mirrored for the right one
IN=(14,-4,26, 10,0,0, .6,-1,0, 75)
ARMS={"left":[(0,IN),(3.5,IN),(4,(26,16,-22, 40,-10,-30, 1,-.3,-.4, 5)),(4.35,(44,15,-9, 10,-96,-20, .5,-1,-.6, 62)),(9,(44,14,-9, 10,-96,-20, .5,-1,-.6, 66)),(16,(45,18,-9, 10,-96,-24, .5,-1,-.6, 58)),
              (27.7,(44,14,-9, 10,-96,-20, .5,-1,-.6, 64)),(28.2,(45,17,-7, 10,-80,-20, .5,-1,-.6, 30)),(28.8,(38,14,18, 10,-40,0, .6,-1,0, 50)),(29.3,IN)],
      "right":[(0,IN),(4.2,IN),(4.7,(24,-2,-22, 40,-10,-30, 1,-.3,-.4, 5)),(5.05,(43,-12,-9, 4,-96,6, .5,-1,-.5, 62)),(9,(43,-13,-9, 4,-96,6, .5,-1,-.5, 66)),(21.2,(43,-12,-9, 4,-96,6, .5,-1,-.5, 60)),
               # it lets go and holds its hand out, palm up, like the altar
               (22.4,(43,-32,-30, -10,-40,150, .8,-.8,0, 50)),(23.8,(33,-45,-46, -12,-4,180, .9,-.7,0, 12)),(25.6,(32,-44,-48, -14,-4,180, .9,-.7,0, 6)),
               # both hands leave by the outside, never across the face
               (26.5,(35,-46,-38, -10,-6,180, .9,-.7,0, 55)),(27.6,(38,-50,-4, -6,-6,170, .9,-.7,0, 70)),(28.5,(30,-46,30, 0,0,150, .8,-1,0, 75)),(29.3,IN)]}
ARMS={s:[(0,IN)]+[(t+AFTER,v) for t,v in rows[1:]] for s,rows in ARMS.items()}
# the guest stands in the fist, thumb up: carried out, shown, then thrown over the edge
ARMS["right"][1:1]=[(3.3,(14,-4,26, 0,10,-90, .6,-1,0, 70)),(4.2,(22,6,-30, 0,22,-90, .7,-1,0, 70)),(4.9,(20,12,-34, 0,34,-90, .7,-1,0, 66)),(5.3,(20,13,-33, 0,38,-90, .7,-1,0, 72)),
                    (5.85,(25,32,-4, 0,98,-90, 1,-.5,0, 74)),(6.55,(13,-12,-52, 0,-52,-90, .9,-.7,0, 8)),(7,(15,-14,-44, 0,-40,-90, .9,-.7,0, 20)),(7.8,IN)]
CURL=[(6.08,74),(6.22,2)]  # in the middle of the swing
def clips():
    out={}
    def key(b,ch,t,v): out.setdefault(b,{}).setdefault(ch,[]).append((t,tuple(float(x) for x in v)))
    for s,k in SIDE.items():
        last=[None]*3; times=sorted({round(i*.5,2) for i in range(int(LENGTH*2)+1)}|{t for t,_ in ARMS[s]}|{round(3.5+.125*i,3) for i in range(14)}|{round(21+AFTER+.25*i,2) for i in range(33)}|({round(3.3+.1*i,2) for i in range(26)}|{round(SWING[0]+.05*i,3) for i in range(15)} if s=="right" else set()))
        for t in times:
            v=pose(s,t); w=(k*v[0],v[1]+.5*math.sin(t*1.3),v[2])
            # the elbow line and the palm are given for the left arm
            ang=arm(s,w,(v[3],k*v[4],k*v[5]),(k*v[6],v[7],v[8]))
            for i,(b,a) in enumerate(zip(("arm_","forearm_","hand_"),ang)):
                if last[i] is not None: a=min(((a+np.array(q)*360) for q in((0,0,0),(0,0,1),(0,0,-1),(1,0,0),(-1,0,0),(1,0,1),(-1,0,-1),(1,0,-1),(-1,0,1))),key=lambda c:np.abs(c-last[i]).sum())
                last[i]=a; key(b+s,"rotation",t,a)
        for t,c in sorted([(t,v[9]) for t,v in ARMS[s]]+(CURL if s=="right" else [])):
            for j in range(4):
                lag=.07*j
                for suffix,g in(("",.75),("b",1),("c",.8)): key(f"finger_{s}_{j+1}{suffix}","rotation",t+(0 if t<7.5 else lag),(-c*g,0,0))
            key(f"thumb_{s}","rotation",t,(-c*.5,0,0)); key(f"thumb_{s}b","rotation",t,(-c*.6,0,0))
    def late(*rows): return [(r[0]+AFTER if r[0] else 0,)+r[1:] for r in rows]
    for t,z,y in late((0,46,0),(4.8,46,0),(6.6,2,0),(7.4,0,0),(12,-2,1),(15.6,-9,-3),(18,-9,-4),(21,-5,-2),(24.5,-10,-5),(26.4,-6,-2),(28.4,46,0),(31,46,0)): key("face","position",t,(0,y,z))
    for t,x,y,z in late((0,0,0,0),(7,0,0,0),(10,-5,4,3),(14,-9,-3,-4),(18,-12,0,5),(22,-9,0,-3),(25.5,-13,0,2),(28,0,0,0)): key("face","rotation",t,(x,y,z))
    # closed, a slit, wide open; it narrows to look closer; blinks
    for t,o in late((0,0),(6.9,0),(7.3,.12),(7.9,.12),(8.3,1.1),(8.8,1),(13.6,1),(13.72,.05),(13.86,1),(14.6,.55),(16.8,.5),(17.6,1.05),(22.6,1),(22.72,.05),(22.86,1),(26.2,.9),(26.9,.25),(27.6,0),(31,0)):
        for b,s,k in(("lid_up",1,.66),("lid_down",-1,.6)): key(b,"scale",t,(1,1-k*o,1)); key(b,"position",t,(0,s*2.2*o,1.2*o))
    # the gaze: searches, finds; (x, y) in pixels
    for t,x,y in late((0,0,0),(8.2,0,2),(8.9,-6,3),(9.5,-6,3),(9.9,6,1),(10.5,6,1),(10.9,0,-5),(16,0,-5),(20,1,-5),(23.5,-2,-5),(27,0,-4)): key("iris","position",t,(x,y,0))
    for k in range(7):
        for t in range(0,LENGTH+1,2): key(f"thorn_{k+1}","rotation",t,(3*math.sin(t*.9+k),0,2*math.sin(t*.7+k*1.7)))
    return {"welcome":(LENGTH,False,out)}
if __name__=="__main__":
    save(model(),Path(__file__).resolve().parents[1]/"rift_host.bbmodel",clips()); print("ok")
