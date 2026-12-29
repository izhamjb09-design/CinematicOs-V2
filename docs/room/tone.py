import numpy as np,cv2,sys
w,h=int(sys.argv[1]),int(sys.argv[2]); a=np.fromfile(sys.argv[3],np.float32).reshape(h,w,3)*float(sys.argv[5])
a=np.clip((a*(2.51*a+.03))/(a*(2.43*a+.59)+.14),0,1)**(1/2.2)
b=(a[:,:,::-1]*255).astype(np.uint8); b=cv2.fastNlMeansDenoisingColored(b,None,float(sys.argv[6]),float(sys.argv[6]),5,15); cv2.imwrite(sys.argv[4],b,[cv2.IMWRITE_JPEG_QUALITY,90])
