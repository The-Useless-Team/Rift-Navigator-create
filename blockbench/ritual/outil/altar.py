"""Altar of the ritual (the hand, chosen by the team on 2 January 2027): writes blockbench/ritual/beckoning_altar.bbmodel, then retouch it in Blockbench."""
from pathlib import Path
from kit import *
STONE=hexes("15101f 211a30 30273f 43375a 5c4d78"); PALE=hexes("38304a 51466a 6c5f88 877aa4 a99cc2"); FLESH=hexes("0b0612 1a0f26 2c1a3d 452a5c 6b4488")
CLAW=hexes("4a2f5c 7d5590 b184bd e39ccb ffd9f2"); RIFT=hexes("6a2fc0 8f4cf0 b46cff dba6ff ffffff"); VOID=hexes("0b0612 0b0612 120a1e 1a0f2a 241438")
FINGERS=[("index",(-3,8,-2),-38,1),("middle",(-.5,8,-3),-4,1.12),("ring",(2,8,-2.6),28,1.02),("little",(3.4,8,0),78,.8),("thumb",(-2.4,7.4,2.4),-165,.85)]
def model():
    m=Model("beckoning_altar",192); r=m.bone("root")
    m.cube(r,(-8,0,-8),(8,3,8),STONE,seed=3); m.cube(r,(-6,3,-6),(6,5,6),PALE,seed=4)
    def crack(side,i,j,w,h):
        d=abs(i-w/2+.5)+abs(j-h/2+.5)
        if side=="up" and d<4.2+((i*7+j*3)%3)*.6: return VOID[(i+j)%3]
        if side=="up" and d<5.4: return("glow",RIFT[(i+j)%2])
    m.cube(r,(-6,5,-6),(6,7,6),STONE,seed=5,deco=crack)
    p=m.bone("palm",(0,6,0),(0,0,0),r); m.cube(p,(-3.5,5,-3),(3.5,9,3),FLESH,seed=6)
    for n,(x,y,z),yaw,k in FINGERS:
        a=m.bone(n,(x,y,z),(0,-yaw,0),p); a1=m.bone(n+"_1",(x,y,z),(-34,0,0),a); L1,L2,L3=8.5*k,7.5*k,8*k
        m.cube(a1,(x-1.4,y-1,z-1.4),(x+1.4,y+L1,z+1.4),FLESH,seed=7); m.cube(a1,(x-1.7,y+L1-1.2,z-1.7),(x+1.7,y+L1+1,z+1.7),FLESH[1:]+CLAW[1:2],seed=11)
        a2=m.bone(n+"_2",(x,y+L1,z),(30,0,0),a1); m.cube(a2,(x-1.15,y+L1,z-1.15),(x+1.15,y+L1+L2,z+1.15),FLESH,seed=8)
        a3=m.bone(n+"_3",(x,y+L1+L2,z),(34,0,0),a2); m.cube(a3,(x-.9,y+L1+L2-.4,z-.9),(x+.9,y+L1+L2+L3*.55,z+.9),CLAW,seed=9); m.cube(a3,(x-.45,y+L1+L2+L3*.5,z-.45),(x+.45,y+L1+L2+L3,z+.45),CLAW[2:],seed=9)
    c=m.bone("core",(0,19,0),(0,0,0),r)
    m.cube(c,(-2,17,-2),(2,21,2),RIFT,rot=(0,45,0),glow=RIFT,seed=9,edge=False,scale=2); m.cube(c,(-1,16,-1),(1,22,1),RIFT,glow=RIFT,seed=8,edge=False,scale=2)
    return m
OPEN=(-20,-4,-10); SHUT=(2,6,22); WIDE=(-32,-14,-16); ASLEEP=(28,62,44)
def hand(keys,lag=.06,wave=0,core=None):
    """keys: [(time, the three joints)]; each finger follows a little later than the one before."""
    out={}
    for i,(n,*_) in enumerate(FINGERS):
        for j in range(3):
            out[f"{n}_{j+1}"]={"rotation":[(t+(i*lag if 0<k<len(keys)-1 else 0),(p[j]+(wave*math.sin(i*1.9+k*2.2+j) if k%2 else 0),0,0)) for k,(t,p) in enumerate(keys)]}
    if core: out["core"]=core
    return out
GONE={"scale":[(0,(0,0,0))]}
def clips():
    breath={f"{n}_{j+1}":{"rotation":[(t,(a*math.sin(t/6*2*math.pi-i*.8-j*.5),0,0)) for t in(0,1,2,3,4,5,6)]} for i,(n,*_) in enumerate(FINGERS) for j,a in((0,2.2),(1,3),(2,4))}
    spin=lambda a,b:[(a,(0,0,0)),(b,(0,(b-a)*150,0))]
    return {
        "idle":(6,True,breath),
        "sleep":(.05,False,hand([(0,ASLEEP)],core=GONE)),
        "rest":(.05,False,hand([(0,OPEN)],core=GONE)),
        # the dragon is dead: it uncurls, stretches, settles
        "wake":(2.6,False,hand([(0,ASLEEP),(.7,(10,40,30)),(1.5,WIDE),(2.6,OPEN)],.1,core=GONE)),
        # the core floats above the palm; the hand recoils, then closes on it all at once
        "take":(3.5,False,hand([(0,OPEN),(.5,OPEN),(1.7,WIDE),(2.1,WIDE),(2.45,(9,16,30)),(2.8,(0,4,20)),(3.5,SHUT)],.035,core={"scale":[(0,(.2,.2,.2)),(.4,(1.15,1.15,1.15)),(.7,(1,1,1)),(2.4,(1,1,1)),(3.5,(.85,.85,.85))],
            "position":[(0,(0,-3,0)),(.5,(0,3,0)),(1.3,(0,2,0)),(2.1,(0,3,0)),(2.6,(0,0,0)),(3.5,(0,0,0))],"rotation":spin(0,3.5)})),
        "hold":(2,True,hand([(0,SHUT),(.5,SHUT),(1,(4,8,25)),(1.5,SHUT),(2,SHUT)],0,1.2,core={"scale":[(0,(.85,.85,.85)),(.5,(1,1,1)),(1,(.8,.8,.8)),(1.5,(1,1,1)),(2,(.85,.85,.85))],"rotation":[(0,(0,165,0)),(2,(0,345,0))]})),
        # the offering is gone
        "release":(1.8,False,hand([(0,SHUT),(.25,(8,14,30)),(1,WIDE),(1.8,OPEN)],.06,core={"scale":[(0,(.85,.85,.85)),(.3,(0,0,0)),(1.8,(0,0,0))]})),
        # refusal: two fingers drum, the others wait
        "refuse":(1,False,{f"{n}_{j+1}":{"rotation":[(0,(0,0,0)),(.15+i*.06,(9 if j==0 else 16,0,0)),(.45+i*.06,(-3,0,0)),(1,(0,0,0))]} for i,(n,*_) in enumerate(FINGERS[:4]) for j in range(3)}),
    }
if __name__=="__main__":
    save(model(),Path(__file__).resolve().parents[1]/"beckoning_altar.bbmodel",clips()); print("ok")
