// Small path tracer: a simple bedroom at dusk made of rounded boxes
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <pthread.h>
typedef struct{float x,y,z;}V;
static inline V v(float a,float b,float c){V r={a,b,c};return r;}
static inline V add(V a,V b){return v(a.x+b.x,a.y+b.y,a.z+b.z);} static inline V sub(V a,V b){return v(a.x-b.x,a.y-b.y,a.z-b.z);} static inline V mul(V a,float k){return v(a.x*k,a.y*k,a.z*k);} static inline V had(V a,V b){return v(a.x*b.x,a.y*b.y,a.z*b.z);}
static inline float dot(V a,V b){return a.x*b.x+a.y*b.y+a.z*b.z;} static inline V norm(V a){return mul(a,1/sqrtf(dot(a,a)));} static inline V cross(V a,V b){return v(a.y*b.z-a.z*b.y,a.z*b.x-a.x*b.z,a.x*b.y-a.y*b.x);}
static inline float mx(float a,float b){return a>b?a:b;} static inline float mn(float a,float b){return a<b?a:b;}
static float box(V p,V c,V h,float r){float x=fabsf(p.x-c.x)-h.x+r,y=fabsf(p.y-c.y)-h.y+r,z=fabsf(p.z-c.z)-h.z+r;float a=mx(x,0),b=mx(y,0),d=mx(z,0);return sqrtf(a*a+b*b+d*d)+mn(mx(x,mx(y,z)),0)-r;}
static float cyl(V p,V c,float r,float h,float e){float d=sqrtf((p.x-c.x)*(p.x-c.x)+(p.z-c.z)*(p.z-c.z))-r+e,y=fabsf(p.y-c.y)-h+e;float a=mx(d,0),b=mx(y,0);return sqrtf(a*a+b*b)+mn(mx(d,y),0)-e;}
static float smin(float a,float b,float k){float h=mx(k-fabsf(a-b),0)/k;return mn(a,b)-h*h*k*.25f;}
// x right, y up, z towards the camera. Back wall z=0, floor y=0
static float map(V p,int*id){float d=1e9f,t;
#define P(e,i) t=(e);if(t<d){d=t;*id=i;}
 P(p.z,1) P(p.y,2) P(3.0f-p.y,3) P(p.x+3.6f,1)
 // right wall with an opening for the window
 {float w=3.6f-p.x; float o=box(p,v(3.6f,1.55f,1.75f),v(.6f,1.05f,1.25f),.0f); P(mx(w,-o),1) P(box(p,v(3.62f,1.55f,1.75f),v(.03f,1.05f,.02f),.005f),9) P(mx(box(p,v(3.62f,1.55f,1.75f),v(.04f,1.1f,1.3f),.0f),-box(p,v(3.62f,1.55f,1.75f),v(.3f,1.04f,1.24f),.0f)),9)}
 // curtain
 {float f=.035f*sinf(p.z*42)+.012f*sinf(p.z*17+1);float c=box(v(p.x+f,p.y,p.z),v(3.46f,1.42f,.42f),v(.05f,1.4f,.34f),.03f)*.6f;P(c,8)}
 {float g=box(p,v(-.35f,.6f,1.12f),v(1.32f,.66f,1.16f),0);if(g>.25f){P(g,4)}else{
 // headboard, bed base, mattress, cover
 P(box(p,v(-.35f,.72f,.07f),v(1.28f,.52f,.07f),.05f),4)
 P(box(p,v(-.35f,.17f,1.25f),v(1.12f,.13f,1.12f),.03f),5)
 {float m=box(p,v(-.35f,.42f,1.2f),v(1.07f,.15f,1.08f),.09f);P(m,6)
  float w=.012f*sinf(p.x*5+p.z*3)+.008f*sinf(p.x*11-p.z*6);float c=box(v(p.x,p.y+w,p.z),v(-.35f,.42f,1.62f),v(1.14f,.2f,.76f),.13f)*.85f;P(c,7)
  float th=box(v(p.x,p.y+w*.6f,p.z),v(-.35f,.46f,1.98f),v(1.17f,.19f,.24f),.1f)*.85f;P(th,11)}
 for(int i=0;i<2;i++){float X=-.87f+i*1.04f;V q=sub(p,v(X,.76f,.36f));float c=.88f,s=.47f;V r=v(q.x,q.y*c+q.z*s,-q.y*s+q.z*c);float b=.1f-.045f*(r.x*r.x/.2f+r.y*r.y/.09f);float e=box(r,v(0,0,0),v(.44f,.25f,mx(b,.03f)),.03f)*.6f;P(e,6)}
 {V q=sub(p,v(-.35f,.72f,.58f));float c=.85f,s=.52f;V r=v(q.x,q.y*c+q.z*s,-q.y*s+q.z*c);float b=.085f-.04f*(r.x*r.x/.09f+r.y*r.y/.05f);P(box(r,v(0,0,0),v(.33f,.17f,mx(b,.025f)),.025f)*.6f,11)}
 }}
 {float g=box(p,v(1.42f,.5f,.3f),v(.32f,.5f,.28f),0);if(g>.2f){P(g,5)}else{
 // bedside table and lamp
 P(box(p,v(1.42f,.24f,.3f),v(.3f,.2f,.25f),.03f),5) P(cyl(p,v(1.42f,.53f,.28f),.075f,.1f,.03f),10) 
 {float l=mx(cyl(p,v(1.42f,.83f,.28f),.17f,.13f,.01f),-cyl(p,v(1.42f,.83f,.28f),.16f,.2f,.01f))*.8f;P(l,12)} P(cyl(p,v(1.42f,.68f,.28f),.012f,.08f,.004f),10)
 {V q=sub(p,v(1.42f,.8f,.28f));P(sqrtf(dot(q,q))-.055f,13)}
 }}
 // rug
 P(box(p,v(-.1f,.012f,2.35f),v(1.9f,.012f,.95f),.01f),14)
 // one round picture-less wall light line: a slim shelf
 {float g=box(p,v(-.35f,2.02f,.06f),v(.97f,.2f,.07f),0);if(g>.2f){P(g,5)}else{
 P(box(p,v(-.35f,1.86f,.05f),v(.95f,.012f,.05f),.008f),5)}}
 return d;}
static unsigned rs(unsigned*s){unsigned x=*s;x^=x<<13;x^=x>>17;x^=x<<5;return *s=x;} static float rf(unsigned*s){return (rs(s)>>8)*(1.0f/16777216);}
static V hue(int id,V p){switch(id){case 1:return v(.74f,.69f,.62f);case 2:{float b=floorf((p.x+9)/.19f);float n=sinf(b*91.7f)*.5f+.5f;float e=fabsf((p.x+9)/.19f-b-.5f)>.487f?.6f:1;return mul(v(.47f+.07f*n,.34f+.05f*n,.235f+.04f*n),e);}case 3:return v(.84f,.82f,.78f);case 4:return v(.5f,.45f,.4f);case 5:return v(.4f,.27f,.18f);case 6:return v(.87f,.85f,.81f);case 7:return v(.8f,.76f,.7f);case 8:return v(.8f,.78f,.75f);case 9:return v(.12f,.11f,.11f);case 10:return v(.55f,.5f,.45f);case 11:return v(.36f,.42f,.47f);case 14:return v(.68f,.63f,.56f);case 15:return v(.7f,.5f,.4f);case 16:return v(.3f,.34f,.36f);}return v(.8f,.75f,.65f);}
static V sky(V d){float t=mx(0,mn(1,d.y*2.2f+.38f));V a=v(.95f,.5f,.42f),b=v(.16f,.25f,.56f);return mul(add(mul(a,1-t),mul(b,t)),.8f);}
static int march(V o,V d,float*T,int*id){float t=.002f;for(int i=0;i<150;i++){V p=add(o,mul(d,t));if(p.x>3.9f||t>14)return 0;float k=map(p,id);if(k<.0007f*(1+t)){*T=t;return 1;}t+=k*.95f;}*T=t;return 1;}
static V nrm(V p){int i;float e=.0012f;return norm(v(map(v(p.x+e,p.y,p.z),&i)-map(v(p.x-e,p.y,p.z),&i),map(v(p.x,p.y+e,p.z),&i)-map(v(p.x,p.y-e,p.z),&i),map(v(p.x,p.y,p.z+e),&i)-map(v(p.x,p.y,p.z-e),&i)));}
static int vis(V a,V b,int skip){V d=sub(b,a);float L=sqrtf(dot(d,d));d=mul(d,1/L);float t=.004f;int id=0;for(int i=0;i<110;i++){if(t>L-.07f)return 1;float k=map(add(a,mul(d,t)),&id);if(k<.0008f){if(id==13)return 1;if(id==skip){t+=.03f;continue;}return 0;}t+=k;}return 0;}
static V trace(V o,V d,unsigned*s){V L=v(0,0,0),T=v(1,1,1);
 for(int b=0;b<3;b++){float t;int id=0;if(!march(o,d,&t,&id)){L=add(L,had(T,sky(d)));break;}
  V p=add(o,mul(d,t));if(id==13){if(b==0)L=add(L,had(T,v(3,2.1f,1.2f)));break;}
  V n=nrm(p);if(dot(n,d)>0)n=mul(n,-1);V c=hue(id,p);if(id==12){L=add(L,had(T,b?v(.5f,.33f,.18f):v(1.7f,1.12f,.62f)));if(b==0){}break;}
  T=had(T,c);V q=add(p,mul(n,.004f));
  // lamp
  {V r;do r=v(rf(s)*2-1,rf(s)*2-1,rf(s)*2-1);while(dot(r,r)>1);V l=add(v(1.42f,.82f,.28f),mul(r,.12f));V e=sub(l,q);float r2=dot(e,e);float k=dot(n,e)/sqrtf(r2);if(k>0&&vis(q,l,12)){float sh=1;V el=norm(e);if(fabsf(el.y)<.6f)sh=.4f;L=add(L,had(T,mul(v(1,.7f,.42f),.62f*sh*k/(r2+.02f))));}}
  // window
  {V l=v(3.6f,.52f+rf(s)*2.06f,.52f+rf(s)*2.46f);V e=sub(l,q);float r2=dot(e,e),r=sqrtf(r2);V el=mul(e,1/r);float k=dot(n,el),k2=el.x;if(k>0&&k2>0&&vis(q,l,99))L=add(L,had(T,mul(sky(el),5.06f*k*k2/(r2*3.1416f+.1f)*2.1f)));}
  // cove light above the headboard
  {V l=v(-1.25f+rf(s)*1.8f,1.835f,.07f);V e=sub(l,q);float r2=dot(e,e),r=sqrtf(r2);V el=mul(e,1/r);float k=dot(n,el),k2=mx(0,el.y);if(k>0&&k2>0&&vis(q,l,99))L=add(L,had(T,mul(v(1,.68f,.4f),.42f*k*k2/(r2+.03f))));}
  float a=6.2832f*rf(s),u=rf(s),w=sqrtf(u);V x=norm(cross(fabsf(n.x)>.5f?v(0,1,0):v(1,0,0),n)),y=cross(n,x);d=norm(add(add(mul(x,cosf(a)*w),mul(y,sinf(a)*w)),mul(n,sqrtf(1-u))));o=q;
  // the window was counted above, so a ray that leaves adds nothing more
  if(b==2){L=add(L,mul(T,.16f));}
 else{int id2;float t2;if(!march(o,d,&t2,&id2))break;}}
 return L;}
static int W,H,N,G;static float*im;static int next=0;static pthread_mutex_t mu=PTHREAD_MUTEX_INITIALIZER;
static void*work(void*a){for(;;){pthread_mutex_lock(&mu);int y=next++;pthread_mutex_unlock(&mu);if(y>=H)return 0;unsigned s=y*7919u+17u;V eye=v(.25f,1.42f,5.5f),at=v(.62f,1.2f,0),f=norm(sub(at,eye)),r=norm(cross(f,v(0,1,0))),u=cross(r,f);float k=.68f;
 for(int x=0;x<W;x++){float*o=im+(y*W+x)*8;for(int i=0;i<N;i++){float jx=G?(i%2+.5f)/2:rf(&s),jy=G?(i/2+.5f)/2:rf(&s);float px=((x+jx)/W*2-1)*k,py=(1-(y+jy)/H*2)*k*H/W-.155f;V d=norm(add(f,add(mul(r,px),mul(u,py))));
  float t;int id=0;V al,n=v(0,0,0);int hit=march(eye,d,&t,&id);float own=0;if(!hit){al=sky(d);t=9;own=1;}else{V p=add(eye,mul(d,t));al=hue(id,p);n=nrm(p);if(id==12){al=v(1.7f,1.12f,.62f);own=1;}if(id==13){al=v(3,2.1f,1.2f);own=1;}}
  if(G){o[0]+=al.x;o[1]+=al.y;o[2]+=al.z;o[3]+=n.x;o[4]+=n.y;o[5]+=n.z;o[6]+=t;o[7]+=own;}
  else{V l=own?v(0,0,0):trace(eye,d,&s);l=v(l.x/al.x,l.y/al.y,l.z/al.z);float m=mx(l.x,mx(l.y,l.z));if(m>5)l=mul(l,5/m);o[0]+=l.x;o[1]+=l.y;o[2]+=l.z;o[3]+=n.x;o[4]+=n.y;o[5]+=n.z;o[6]+=t;o[7]+=own;}}
  for(int j=0;j<8;j++)o[j]/=N;}}}
int main(int c,char**a){W=atoi(a[1]);H=atoi(a[2]);N=atoi(a[3]);G=atoi(a[5]);im=calloc(W*H,32);pthread_t t[2];for(int i=0;i<2;i++)pthread_create(t+i,0,work,0);for(int i=0;i<2;i++)pthread_join(t[i],0);FILE*f=fopen(a[4],"wb");fwrite(im,32,W*H,f);fclose(f);}
