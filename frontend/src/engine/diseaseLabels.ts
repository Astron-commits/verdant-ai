// Etiquetas del modelo de enfermedades de hoja (PlantVillage, 38 clases, mismo orden que el modelo),
// con su cultivo, nombre en español y la ficha equivalente de la base local cuando existe.
// kbProblem: nombre de la ficha en 03-diseases.json / 04-pests.json (se busca por el comienzo del nombre).
export interface DiseaseLabel {
  crop: string; cropEs: string; kbSpecies: string | null; family: string;
  name: string; healthy: boolean; kbProblem: string | null;
}

const C = {
  apple: ['Manzano', 'Malus domestica', 'Rosaceae'], blueberry: ['Arándano', null, 'Ericaceae'],
  cherry: ['Cerezo', null, 'Rosaceae'], corn: ['Maíz', 'Zea mays', 'Poaceae'], grape: ['Vid', 'Vitis vinifera', 'Vitaceae'],
  orange: ['Naranjo', null, 'Rutaceae'], peach: ['Melocotonero', null, 'Rosaceae'],
  pepper: ['Pimiento', 'Capsicum annuum', 'Solanaceae'], potato: ['Papa', 'Solanum tuberosum', 'Solanaceae'],
  raspberry: ['Frambueso', null, 'Rosaceae'], soybean: ['Soya', null, 'Fabaceae'],
  squash: ['Calabacín o calabaza', 'Cucurbita pepo', 'Cucurbitaceae'], strawberry: ['Fresa', 'Fragaria × ananassa', 'Rosaceae'],
  tomato: ['Tomate', 'Solanum lycopersicum', 'Solanaceae'],
} as const;

const L = (crop: keyof typeof C, name: string, kbProblem: string | null = null, healthy = false): DiseaseLabel => ({
  crop, cropEs: C[crop][0], kbSpecies: C[crop][1], family: C[crop][2], name, healthy, kbProblem,
});

export const DISEASE_LABELS: DiseaseLabel[] = [
  L('apple', 'Sarna del manzano', 'Sarna del manzano'),
  L('apple', 'Podredumbre negra del manzano (Botryosphaeria obtusa)'),
  L('apple', 'Roya del manzano y el enebro (Gymnosporangium)', 'Roya (general)'),
  L('apple', 'Hoja de manzano sana', null, true),
  L('blueberry', 'Hoja de arándano sana', null, true),
  L('cherry', 'Oídio del cerezo', 'Oídio'),
  L('cherry', 'Hoja de cerezo sana', null, true),
  L('corn', 'Mancha gris de la hoja del maíz (Cercospora)'),
  L('corn', 'Roya común del maíz', 'Roya (general)'),
  L('corn', 'Tizón norteño de la hoja del maíz'),
  L('corn', 'Hoja de maíz sana', null, true),
  L('grape', 'Podredumbre negra de la vid'),
  L('grape', 'Yesca de la vid'),
  L('grape', 'Mancha foliar de la vid (Isariopsis)'),
  L('grape', 'Hoja de vid sana', null, true),
  L('orange', 'Enverdecimiento de los cítricos (HLB)'),
  L('peach', 'Mancha bacteriana del melocotonero'),
  L('peach', 'Hoja de melocotonero sana', null, true),
  L('pepper', 'Mancha bacteriana del pimiento', 'Mancha bacteriana del tomate y pimiento'),
  L('pepper', 'Hoja de pimiento sana', null, true),
  L('potato', 'Tizón temprano de la papa', 'Tizón temprano'),
  L('potato', 'Tizón tardío de la papa', 'Tizón tardío'),
  L('potato', 'Hoja de papa sana', null, true),
  L('raspberry', 'Hoja de frambueso sana', null, true),
  L('soybean', 'Hoja de soya sana', null, true),
  L('squash', 'Oídio de la calabaza', 'Oídio'),
  L('strawberry', 'Quemadura de la hoja de la fresa (Diplocarpon earlianum)'),
  L('strawberry', 'Hoja de fresa sana', null, true),
  L('tomato', 'Mancha bacteriana del tomate', 'Mancha bacteriana del tomate y pimiento'),
  L('tomato', 'Tizón temprano del tomate', 'Tizón temprano'),
  L('tomato', 'Tizón tardío del tomate', 'Tizón tardío'),
  L('tomato', 'Moho de la hoja del tomate (Passalora fulva)'),
  L('tomato', 'Septoriosis del tomate (Septoria lycopersici)'),
  L('tomato', 'Araña roja en tomate', 'Araña roja'),
  L('tomato', 'Mancha diana del tomate (Corynespora cassiicola)'),
  L('tomato', 'Virus del rizado amarillo del tomate', 'Virus del rizado amarillo del tomate'),
  L('tomato', 'Virus del mosaico del tomate', 'Virus del mosaico'),
  L('tomato', 'Hoja de tomate sana', null, true),
];

export const DISEASE_MODEL = {
  url: 'https://huggingface.co/onnx-community/mobilenet_v2_1.0_224-plant-disease-identification-ONNX/resolve/95110a1ffcc188d1b5a36524d52e303e40c2403d/onnx/model_fp16.onnx',
  name: 'MobileNetV2 PlantVillage (onnx-community/mobilenet_v2_1.0_224-plant-disease-identification-ONNX)',
};
