package ai.verdant.vision;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import javax.imageio.ImageIO;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import ai.verdant.config.VerdantProperties;
import ai.verdant.image.PreparedImage;
import ai.verdant.vision.VisualFindings.ClefPrediction;
import ai.verdant.vision.VisualFindings.ClipPrediction;
import ai.verdant.vision.VisualFindings.DiseasePrediction;
import ai.verdant.vision.VisualFindings.Family;
import ai.verdant.vision.VisualFindings.Organ;
import ai.verdant.vision.VisualFindings.PhotoVision;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reconocimiento visual en el servidor con ONNX Runtime, con los mismos modelos y el mismo preprocesado que la
 * edición del navegador (frontend/src/engine/vision.ts):
 * <ul>
 * <li>Pl@ntNet MobileNetV4 (PlantCLEF 2024): especie entre 7 806 plantas.</li>
 * <li>MobileCLIP-S0 (codificador de imagen): qué muestra la foto y especies de la base local que Pl@ntNet no
 * cubre, comparando con vectores de texto precalculados (clip-classes.json).</li>
 * <li>MobileNetV2 PlantVillage: enfermedades o estado sano en hojas de 14 cultivos (solo en fotos de hojas).</li>
 * </ul>
 * Los modelos se instalan con scripts/download-models.sh en {@code verdant.vision.models-dir}.
 */
@Component
public class OnnxVisionAnalyzer implements VisionAnalyzer, AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(OnnxVisionAnalyzer.class);
    static final String CLEF_FILE = "plantclef-mnv4s-fp16.onnx";
    static final String CLIP_FILE = "mobileclip-s0-vision-fp16.onnx";
    static final String DISEASE_FILE = "plant-disease-mnv2-fp16.onnx";
    static final String CLEF_NAME = "Pl@ntNet MobileNetV4-Conv-S (PlantCLEF 2024)";
    static final String CLIP_NAME = "MobileCLIP-S0 (Apple)";

    record ClipClasses(int dim, double scale, List<ClipSpecies> species, List<ClipOrgan> organs) { }

    record ClipSpecies(String key, String kb, String es, boolean inClef, String emb) { }

    record ClipOrgan(String code, String emb) { }

    record ClefLabels(List<String> species, List<String> genus, List<String> family) { }

    private record Loaded(OrtSession clef, OrtSession clip, OrtSession disease, List<ClipSpecies> clipClasses,
                          float[][] clipVectors, List<String> organCodes, float[][] organVectors, double scale,
                          ClefLabels labels, Map<String, int[]> kbIndex) { }

    private final Path dir;
    private final OrtEnvironment env = OrtEnvironment.getEnvironment();
    private volatile Loaded loaded;

    public OnnxVisionAnalyzer(VerdantProperties props) {
        this.dir = Path.of(props.vision() == null ? "models" : props.vision().modelsDir());
    }

    @Override
    public List<String> models() {
        try {
            Loaded m = load();
            List<String> out = new ArrayList<>(List.of(CLEF_NAME, CLIP_NAME));
            if (m.disease() != null) out.add(DiseaseLabels.model().name());
            return out;
        } catch (VisionUnavailableException e) {
            return List.of();
        }
    }

    private Loaded load() {
        Loaded m = loaded;
        if (m != null) return m;
        synchronized (this) {
            if (loaded != null) return loaded;
            try {
                JsonMapper json = JsonMapper.builder().build();
                ClipClasses cc = json.readValue(dir.resolve("clip-classes.json").toFile(), ClipClasses.class);
                ClefLabels labels = json.readValue(dir.resolve("plantclef-labels.json").toFile(), ClefLabels.class);
                OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
                opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
                OrtSession clef = env.createSession(dir.resolve(CLEF_FILE).toString(), opts);
                OrtSession clip = env.createSession(dir.resolve(CLIP_FILE).toString(), opts);
                OrtSession disease = null;
                if (Files.exists(dir.resolve(DISEASE_FILE))) {
                    try {
                        disease = env.createSession(dir.resolve(DISEASE_FILE).toString(), opts);
                    } catch (OrtException e) {
                        log.warn("No se pudo cargar el modelo de hojas: {}", e.getMessage());
                    }
                } else {
                    log.warn("Modelo de hojas no instalado ({}); la salud se evaluará solo con el análisis de color.",
                            dir.resolve(DISEASE_FILE));
                }
                Map<String, int[]> kbIndex = new LinkedHashMap<>();
                for (ClipSpecies s : cc.species()) {
                    if (s.kb() == null || !s.inClef()) continue;
                    boolean genusOnly = s.kb().endsWith("spp.");
                    String g = s.kb().split(" ")[0];
                    int[] idx = IntStream.range(0, labels.species().size())
                            .filter(i -> genusOnly ? labels.genus().get(i).equals(g) : binomial(labels.species().get(i)).equals(s.kb()))
                            .toArray();
                    kbIndex.put(s.kb(), idx);
                }
                float[][] clipVectors = cc.species().stream().map(s -> decode(s.emb())).toArray(float[][]::new);
                float[][] organVectors = cc.organs().stream().map(o -> decode(o.emb())).toArray(float[][]::new);
                loaded = new Loaded(clef, clip, disease, cc.species(), clipVectors,
                        cc.organs().stream().map(ClipOrgan::code).toList(), organVectors, cc.scale(), labels, kbIndex);
                log.info("Modelos de reconocimiento cargados desde {}", dir.toAbsolutePath());
                return loaded;
            } catch (OrtException | RuntimeException e) {
                throw new VisionUnavailableException("Los modelos de reconocimiento no están instalados en "
                        + dir.toAbsolutePath() + ". Ejecuta scripts/download-models.sh.", e);
            }
        }
    }

    @Override
    public VisualFindings analyze(List<PreparedImage> images) {
        Loaded m = load();
        List<PhotoVision> out = new ArrayList<>();
        try {
            for (PreparedImage p : images) out.add(analyzePhoto(m, p.slot(), decodeImage(p.jpegBytes())));
        } catch (OrtException | IOException e) {
            throw new VisionUnavailableException("Error al ejecutar los modelos de reconocimiento.", e);
        }
        List<String> models = new ArrayList<>(List.of(CLEF_NAME, CLIP_NAME));
        if (m.disease() != null) models.add(DiseaseLabels.model().name());
        return new VisualFindings(out, models, m.disease() != null, List.copyOf(m.kbIndex().keySet()));
    }

    private PhotoVision analyzePhoto(Loaded m, int slot, BufferedImage img) throws OrtException {
        // MobileCLIP: qué muestra la foto y especies por similitud con los textos precalculados.
        float[] emb = run(m.clip(), "image_embeds", centerCrop(img, 256, 256), new float[] {0, 0, 0}, new float[] {1, 1, 1});
        double norm = 0;
        for (float x : emb) norm += x * x;
        norm = Math.sqrt(norm);
        float[] e = new float[emb.length];
        for (int i = 0; i < emb.length; i++) e[i] = (float) (emb[i] / norm);
        double[] organP = softmax(dots(m.organVectors(), e), m.scale());
        List<Organ> organs = new ArrayList<>();
        for (int i = 0; i < organP.length; i++) organs.add(new Organ(m.organCodes().get(i), r3(organP[i])));
        organs.sort(Comparator.comparingDouble(Organ::prob).reversed());
        double[] clipP = softmax(dots(m.clipVectors(), e), m.scale());
        List<ClipPrediction> clip = topK(clipP, 5).stream().map(i -> {
            ClipSpecies c = m.clipClasses().get(i);
            return new ClipPrediction(c.key(), c.kb(), c.es(), r3(clipP[i]));
        }).toList();
        // Pl@ntNet: especie entre 7 806.
        float[] logits = run(m.clef(), "logits", resize(img, 512, 512),
                new float[] {0.485f, 0.456f, 0.406f}, new float[] {0.229f, 0.224f, 0.225f});
        double[] cp = softmax(logits, 1);
        ClefLabels l = m.labels();
        List<ClefPrediction> clef = topK(cp, 5).stream()
                .map(i -> new ClefPrediction(l.species().get(i), l.genus().get(i), l.family().get(i), r3(cp[i]))).toList();
        Map<String, Double> clefKb = new LinkedHashMap<>();
        m.kbIndex().forEach((kb, idx) -> {
            double s = 0;
            for (int i : idx) s += cp[i];
            if (s >= 0.01) clefKb.put(kb, r3(s));
        });
        Map<String, Double> fam = new HashMap<>();
        for (int i = 0; i < cp.length; i++) fam.merge(l.family().get(i), cp[i], Double::sum);
        Map.Entry<String, Double> top = fam.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow();
        // Enfermedades de hoja (PlantVillage): solo si la foto muestra hojas de cerca.
        DiseasePrediction disease = null;
        List<DiseasePrediction> top3 = List.of();
        if (m.disease() != null && "HOJA".equals(organs.get(0).code())) {
            double[] dp = softmax(run(m.disease(), "logits", centerCrop(img, 256, 224),
                    new float[] {0.5f, 0.5f, 0.5f}, new float[] {0.5f, 0.5f, 0.5f}), 1);
            top3 = topK(dp, 3).stream().map(i -> new DiseasePrediction(i, r3(dp[i]))).toList();
            disease = top3.get(0);
        }
        return new PhotoVision(slot, organs, clef, clefKb, new Family(top.getKey(), r3(top.getValue())), clip, disease, top3);
    }

    // ------------------------------------------------------------------ preprocesado

    private float[] run(OrtSession s, String output, BufferedImage img, float[] mean, float[] std) throws OrtException {
        int w = img.getWidth();
        int h = img.getHeight();
        int n = w * h;
        float[] data = new float[3 * n];
        int[] rgb = img.getRGB(0, 0, w, h, null, 0, w);
        for (int i = 0; i < n; i++) {
            int px = rgb[i];
            data[i] = (((px >> 16) & 0xff) / 255f - mean[0]) / std[0];
            data[n + i] = (((px >> 8) & 0xff) / 255f - mean[1]) / std[1];
            data[2 * n + i] = ((px & 0xff) / 255f - mean[2]) / std[2];
        }
        try (OnnxTensor t = OnnxTensor.createTensor(env, FloatBuffer.wrap(data), new long[] {1, 3, h, w});
             OrtSession.Result r = s.run(Map.of("pixel_values", t))) {
            OnnxTensor o = (OnnxTensor) r.get(output).orElseThrow();
            FloatBuffer fb = o.getFloatBuffer();
            float[] out = new float[fb.remaining()];
            fb.get(out);
            return out;
        }
    }

    static BufferedImage decodeImage(byte[] bytes) throws IOException {
        try (InputStream in = new ByteArrayInputStream(bytes)) {
            BufferedImage img = ImageIO.read(in);
            if (img == null) throw new IOException("Imagen no legible");
            return img;
        }
    }

        /** Escala por pasos (como mucho a la mitad en cada uno) para un resultado parecido al del navegador. */
    static BufferedImage resize(BufferedImage src, int w, int h) {
        BufferedImage cur = src;
        while (true) {
            int nw = cur.getWidth() / 2 >= w ? cur.getWidth() / 2 : w;
            int nh = cur.getHeight() / 2 >= h ? cur.getHeight() / 2 : h;
            BufferedImage next = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = next.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(cur, 0, 0, nw, nh, null);
            g.dispose();
            cur = next;
            if (nw == w && nh == h) return cur;
        }
    }

    /** Redimensiona el lado corto a {@code shortSide} y recorta el centro a {@code crop}×{@code crop}. */
    static BufferedImage centerCrop(BufferedImage src, int shortSide, int crop) {
        double k = (double) shortSide / Math.min(src.getWidth(), src.getHeight());
        int size = (int) Math.round(crop / k);
        int x = Math.max(0, (src.getWidth() - size) / 2);
        int y = Math.max(0, (src.getHeight() - size) / 2);
        size = Math.min(size, Math.min(src.getWidth() - x, src.getHeight() - y));
        return resize(src.getSubimage(x, y, size, size), crop, crop);
    }

    static double[] softmax(float[] v, double scale) {
        double[] d = new double[v.length];
        for (int i = 0; i < v.length; i++) d[i] = v[i];
        return softmax(d, scale);
    }

    static double[] softmax(double[] v, double scale) {
        double mx = Double.NEGATIVE_INFINITY;
        for (double x : v) mx = Math.max(mx, x * scale);
        double[] out = new double[v.length];
        double z = 0;
        for (int i = 0; i < v.length; i++) {
            out[i] = Math.exp(v[i] * scale - mx);
            z += out[i];
        }
        for (int i = 0; i < v.length; i++) out[i] /= z;
        return out;
    }

    private static double[] dots(float[][] vectors, float[] e) {
        double[] out = new double[vectors.length];
        for (int k = 0; k < vectors.length; k++) {
            double s = 0;
            for (int i = 0; i < e.length; i++) s += vectors[k][i] * e[i];
            out[k] = s;
        }
        return out;
    }

    private static List<Integer> topK(double[] p, int k) {
        return IntStream.range(0, p.length).boxed().sorted((a, b) -> Double.compare(p[b], p[a])).limit(k).toList();
    }

    private static double r3(double x) {
        return Math.round(x * 1000) / 1000.0;
    }

    private static float[] decode(String b64) {
        ByteBuffer bb = ByteBuffer.wrap(Base64.getDecoder().decode(b64)).order(ByteOrder.LITTLE_ENDIAN);
        float[] out = new float[bb.remaining() / 4];
        bb.asFloatBuffer().get(out);
        return out;
    }

    static String binomial(String s) {
        String t = s.replaceAll("\\s+", " ").replace("× ", "×");
        String[] parts = t.split(" ");
        String b = parts.length >= 2 ? parts[0] + " " + parts[1] : t;
        return b.replace("×", "× ");
    }

    @Override
    public void close() throws OrtException {
        Loaded m = loaded;
        if (m == null) return;
        m.clef().close();
        m.clip().close();
        if (m.disease() != null) m.disease().close();
    }
}
