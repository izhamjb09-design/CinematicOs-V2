import cv2, torch, os, time, numpy as np
from spandrel import ModelLoader
m = ModelLoader(device='cpu').load_from_file('m.pth').model.eval(); os.makedirs('out', exist_ok=True); T, P = 192, 16
for n in ('kl', 'cosy'):
    t0 = time.time(); a = cv2.imread(f'.github/upscale/{n}.png')[..., ::-1].astype(np.float32) / 255; h, w = a.shape[:2]
    b = np.pad(a, ((P, P), (P, P), (0, 0)), 'reflect'); o = np.zeros((h * 4, w * 4, 3), np.float32)
    with torch.inference_mode():
        for y in range(0, h, T):
            for x in range(0, w, T):
                hh, ww = min(T, h - y), min(T, w - x); c = torch.from_numpy(b[y:y + hh + 2 * P, x:x + ww + 2 * P].transpose(2, 0, 1).copy())[None]
                r = m(c)[0].numpy().transpose(1, 2, 0); o[y * 4:(y + hh) * 4, x * 4:(x + ww) * 4] = r[P * 4:(P + hh) * 4, P * 4:(P + ww) * 4]
    cv2.imwrite(f'out/{n}.jpg', (o.clip(0, 1) * 255).round().astype(np.uint8)[..., ::-1], [cv2.IMWRITE_JPEG_QUALITY, 96]); print(n, o.shape, round(time.time() - t0), 's', flush=True)
