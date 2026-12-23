# Mirrors core/hrv Baseline.kt (7-day mean, >=4; median and 1.4826*MAD of the 60 days before, >=21).
# Values are in units of the day-to-day SD; noise is AR(1) with lag-1 correlation rho; adherence p.
import random, math, statistics as st
from multiprocessing import Pool
def ser(rng,n,rho,p,shift=lambda t:0.0):
    x=rng.gauss(0,1); out=[]; s=math.sqrt(1-rho*rho)
    for t in range(n):
        if t: x=rho*x+s*rng.gauss(0,1)
        out.append(x+shift(t) if rng.random()<p else None)
    return out
def med(v):
    v=sorted(v); m=len(v)//2
    return v[m] if len(v)%2 else (v[m-1]+v[m])/2
def ev(x,d):
    """(7-day mean deviation, today's deviation) in robust reference SDs, or None"""
    ref=[v for v in x[d-66:d-6] if v is not None]; rec=[v for v in x[d-6:d+1] if v is not None]
    if len(ref)<21: return None,None
    c=med(ref); sp=1.4826*med([abs(v-c) for v in ref])
    if sp==0: return None,None
    return ((sum(rec)/len(rec)-c)/sp if len(rec)>=4 else None, (x[d]-c)/sp if x[d] is not None else None)
def noise(a):
    rho,p,seed=a; rng=random.Random(seed); ks=(.5,.75,1.0); hit=[0]*3; ep=[0]*3; n=0; one=0; m=0; c3=0
    for _ in range(60):
        x=ser(rng,66+730,rho,p); prev=[0]*3; run=0
        for d in range(66,len(x)):
            w,t=ev(x,d)
            if t is not None: m+=1; one+=abs(t)>1.5
            if w is None: continue
            n+=1
            for i,k in enumerate(ks):
                o=(w>k)-(w<-k); hit[i]+=o!=0; ep[i]+=(o!=0 and o!=prev[i]); prev[i]=o
    yrs=60*2
    return f"noise rho={rho} adherence={p}: 7-day mean outside "+", ".join(f"k={k}: {100*h/n:.0f}% of days, {e/yrs:.0f} episodes/yr" for k,h,e in zip(ks,hit,ep))+f"; single day |z|>1.5: {100*one/m:.0f}%"
def power(a):
    size,length,seed=a; rng=random.Random(seed); R=3000; s=100; res=[]
    days=[length-1] if length<=3 else [6,13,20]
    cnt={(d,k):0 for d in days for k in(.5,.75,1.0)}; one=0; nn={d:0 for d in days}; no=0
    for _ in range(R):
        x=ser(rng,s+22,.2,.85,lambda t:size if s<=t<s+length else 0.0)
        for d in days:
            w,t=ev(x,s+d)
            if w is not None:
                nn[d]+=1
                for k in(.5,.75,1.0): cnt[d,k]+=w<-k
            if d==days[0] and t is not None: no+=1; one+=t<-1.5
    return f"shift {size} SD for {length} days: "+"; ".join(f"day {d+1}: "+", ".join(f"k={k} {100*cnt[d,k]/nn[d]:.0f}%" for k in(.5,.75,1.0)) for d in days)+f"; single-day z<-1.5 on day {days[0]+1}: {100*one/no:.0f}%"
def period(a):
    """Mirrors PeriodTrend.kt: 28 days against 28 earlier days, "clear" beyond 2 standard errors, variance x 1.5."""
    rho,p,size,seed=a; rng=random.Random(seed); clear=0; n=0
    for _ in range(4000):
        x=ser(rng,112,rho,p,lambda t:size if t>=84 else 0.0)
        r=[v for v in x[84:] if v is not None]; e=[v for v in x[:28] if v is not None]
        if min(len(r),len(e))<12: continue
        n+=1; clear+=abs(sum(r)/len(r)-sum(e)/len(e))>2*math.sqrt(1.5*(st.variance(r)/len(r)+st.variance(e)/len(e)))
    return f"4 against 4 weeks, rho={rho} adherence={p}, true change {size} SD: called clear {100*clear/n:.0f}%"
def go(j): return j[0](j[1:])
if __name__=="__main__":
    J=[(noise,r,p,i) for i,(r,p) in enumerate([(0,1),(0,.7),(.2,1),(.2,.7),(.4,.85)])]+[(power,z,l,9) for z,l in((-.5,21),(-1,21),(-1.5,21),(-1,1),(-2,1),(-1,3),(-2,3))]+[(period,r,p,z,5) for z in (0,-1,-1.5) for r,p in ((0,.6),(.2,.6),(.2,1),(.4,.6),(.4,1))]
    with Pool(6) as P:
        for r in P.imap(go,J): print(r,flush=True)
    N=lambda z:.5*math.erfc(z/math.sqrt(2))
    for nm,e in(("RHR sick d=.97",.97),("HRV sick d=.47",.47)):
        for th in(1,1.5,2):
            tp=N(th-e)*10; fp=N(th)*355; print(f"{nm}, alarm at z>{th}: sick day flagged {100*N(th-e):.0f}%, healthy {100*N(th):.0f}%, with 10 sick days/yr {tp:.1f} true vs {fp:.0f} false, PPV {100*tp/(tp+fp):.0f}%")
