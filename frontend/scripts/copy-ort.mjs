// Copia los archivos WebAssembly de ONNX Runtime Web a public/ort/ para servirlos desde la propia página.
import fs from 'node:fs';
const src = new URL('../node_modules/onnxruntime-web/dist/', import.meta.url);
const dst = new URL('../public/ort/', import.meta.url);
fs.mkdirSync(dst, { recursive: true });
for (const f of ['ort-wasm-simd-threaded.wasm', 'ort-wasm-simd-threaded.mjs']) fs.copyFileSync(new URL(f, src), new URL(f, dst));
