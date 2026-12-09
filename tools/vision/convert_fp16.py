"""Convierte el modelo Pl@ntNet (PlantCLEF 2024, MobileNetV4-Conv-S) a media precisión (fp16) para la web.
Uso: pip install onnx onnxconverter-common && python convert_fp16.py model.onnx plantclef-mnv4s-fp16.onnx"""
import sys
import onnx
from onnxconverter_common import float16

model = onnx.load(sys.argv[1])
onnx.save(float16.convert_float_to_float16(model, keep_io_types=True), sys.argv[2])
