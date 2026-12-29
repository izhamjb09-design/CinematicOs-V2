#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
// light w h, guide W H (twice the size): smooths the light along surfaces, then sets it onto the sharp picture
int main(int c,char**a){int w=atoi(a[1]),h=atoi(a[2]),W=atoi(a[3]),H=atoi(a[4]);float*l=malloc(w*h*32),*g=malloc((size_t)W*H*32),*q=malloc(w*h*32),*o=malloc((size_t)W*H*12);FILE*f=fopen(a[5],"rb");fread(l,32,w*h,f);fclose(f);f=fopen(a[6],"rb");fread(g,32,W*H,f);fclose(f);
float kk[5]={.0625f,.25f,.375f,.25f,.0625f};
for(int p=0;p<5;p++){int st=1<<p;float sc=2.2f/(1<<p)+.12f;for(int y=0;y<h;y++)for(int x=0;x<w;x++){float*C=l+(y*w+x)*8,*O=q+(y*w+x)*8;memcpy(O,C,32);if(C[7]>.9f)continue;float s=0,r[3]={0};for(int j=-2;j<=2;j++)for(int i=-2;i<=2;i++){int X=x+i*st,Y=y+j*st;if(X<0||Y<0||X>=w||Y>=h)continue;float*D=l+(Y*w+X)*8;if(D[7]>.1f)continue;float n=C[3]*D[3]+C[4]*D[4]+C[5]*D[5];if(n<=0)continue;n*=n;n*=n;n*=n;n*=n;float dz=fabsf(C[6]-D[6])/(.03f*st+.02f);float lc=log1pf(C[0]+C[1]+C[2])-log1pf(D[0]+D[1]+D[2]);float e=kk[i+2]*kk[j+2]*n*expf(-dz-lc*lc/(sc*sc));s+=e;for(int k=0;k<3;k++)r[k]+=e*D[k];}if(s>1e-6f)for(int k=0;k<3;k++)O[k]=r[k]/s;}float*t=l;l=q;q=t;}
for(int y=0;y<H;y++)for(int x=0;x<W;x++){float*G=g+((size_t)y*W+x)*8,*O=o+((size_t)y*W+x)*3;float fx=(x+.5f)*w/W-.5f,fy=(y+.5f)*h/H-.5f;int X0=floorf(fx),Y0=floorf(fy);float s=0,r[3]={0};for(int j=-1;j<=2;j++)for(int i=-1;i<=2;i++){int X=X0+i,Y=Y0+j;if(X<0||Y<0||X>=w||Y>=h)continue;float*D=l+(Y*w+X)*8;if(D[7]>.1f)continue;float n=G[3]*D[3]+G[4]*D[4]+G[5]*D[5];n=n<0?0:n;n=n*n*n*n;float d2=(X-fx)*(X-fx)+(Y-fy)*(Y-fy);float e=expf(-d2*.9f)*(n+1e-3f)*expf(-fabsf(G[6]-D[6])*18);s+=e;for(int k=0;k<3;k++)r[k]+=e*D[k];}for(int k=0;k<3;k++){float L=s>1e-9f?r[k]/s:0;O[k]=G[k]*(G[7]+(1-G[7])*L);}}
f=fopen(a[7],"wb");fwrite(o,12,(size_t)W*H,f);}
