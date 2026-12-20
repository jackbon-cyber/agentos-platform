"""对 FDE 目录下的图片批量 OCR，输出纯文本，供评估报告引用。"""
import sys
from pathlib import Path

from rapidocr_onnxruntime import RapidOCR

IMAGE_DIR = Path(r"F:\本体+FDE+ontology图")
SUFFIXES = {".png", ".jpg", ".jpeg"}

engine = RapidOCR()

for image_path in sorted(IMAGE_DIR.iterdir()):
    if image_path.suffix.lower() not in SUFFIXES:
        continue
    result, _ = engine(str(image_path))
    print(f"===== {image_path.name} =====")
    if not result:
        print("(无识别文本)")
        continue
    for _box, text, _score in result:
        print(text)
    print()
