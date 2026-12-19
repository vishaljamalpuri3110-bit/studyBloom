import io
from fastapi import FastAPI, File, HTTPException, UploadFile
from PIL import Image

app = FastAPI(title="StudyBloom PaddleOCR Service")
_ocr_engine = None


def get_ocr():
    global _ocr_engine
    if _ocr_engine is None:
        from paddleocr import PaddleOCR  # type: ignore
        _ocr_engine = PaddleOCR(use_angle_cls=True, lang="en")
    return _ocr_engine


@app.get("/health")
def health():
    return {"status": "UP"}


@app.post("/ocr/extract")
async def extract_text(file: UploadFile = File(...)):
    raw = await file.read()
    if not raw or len(raw) > 10 * 1024 * 1024:
        raise HTTPException(status_code=400, detail="Invalid or oversized image")
    try:
        Image.open(io.BytesIO(raw)).verify()
    except Exception as exc:
        raise HTTPException(status_code=400, detail="Unsupported image format") from exc

    ocr = get_ocr()
    import numpy as np
    img = np.array(Image.open(io.BytesIO(raw)).convert("RGB"))
    result = ocr.ocr(img, cls=True)
    lines = []
    if result:
        for page in result:
            if not page:
                continue
            for item in page:
                if item and len(item) >= 2 and item[1]:
                    lines.append(str(item[1][0]))
    return {"text": "\n".join(lines).strip()}
