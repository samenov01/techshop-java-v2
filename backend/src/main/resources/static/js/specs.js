// Ported from the TechShop mobile app (src/specs.ts).
const laptop = [
    { key: 'cpu' }, { key: 'gpu' }, { key: 'ram', unit: 'gb', filter: true, better: 'higher' }, { key: 'ramType' },
    { key: 'storage' }, { key: 'storageSlot' }, { key: 'screen', unit: 'inch', filter: true },
    { key: 'resolution' }, { key: 'refresh', unit: 'hz', filter: true, better: 'higher' }, { key: 'os', filter: true },
    { key: 'weight', unit: 'kg', better: 'lower' }, { key: 'battery', unit: 'wh', better: 'higher' },
];
/** The specification keys an administrator can fill in for each category, in display order. */
export const specDefs = {
    laptops: laptop,
    macbooks: laptop,
    ssd: [
        { key: 'capacity', unit: 'storage', filter: true, better: 'higher' }, { key: 'formFactor', filter: true },
        { key: 'interface', filter: true }, { key: 'protocol' }, { key: 'readSpeed', unit: 'mbs', better: 'higher' },
        { key: 'writeSpeed', unit: 'mbs', better: 'higher' }, { key: 'tbw', unit: 'tb', better: 'higher' },
    ],
    motherboards: [
        { key: 'socket', filter: true }, { key: 'chipset' }, { key: 'formFactor', filter: true },
        { key: 'memoryType', filter: true }, { key: 'memoryFormFactor' }, { key: 'maxMemory', unit: 'gb', better: 'higher' },
        { key: 'memorySlots', unit: 'count', better: 'higher' }, { key: 'm2Slots', unit: 'count', better: 'higher' },
        { key: 'm2Interface' }, { key: 'm2FormFactors' }, { key: 'sata' }, { key: 'pcie' }, { key: 'wifi' },
    ],
    gpus: [
        { key: 'gpuChip', filter: true }, { key: 'vram', unit: 'gb', filter: true, better: 'higher' }, { key: 'vramType' },
        { key: 'interface' }, { key: 'power', unit: 'w', better: 'lower' }, { key: 'psu', unit: 'w' },
        { key: 'dimensions' }, { key: 'powerConnector' },
    ],
    ram: [
        { key: 'memoryType', filter: true }, { key: 'capacity', unit: 'gb', filter: true, better: 'higher' },
        { key: 'speed', unit: 'mts', filter: true, better: 'higher' }, { key: 'modules', unit: 'count' },
        { key: 'timings' }, { key: 'formFactor' }, { key: 'voltage', unit: 'v' },
    ],
    mice: [{ key: 'connection', filter: true }, { key: 'sensor' }, { key: 'weight', unit: 'kg', better: 'lower' }],
    keyboards: [{ key: 'layout', filter: true }, { key: 'switches' }, { key: 'connection', filter: true }],
    headphones: [{ key: 'connection', filter: true }, { key: 'drivers' }, { key: 'microphone' }],
    microphones: [{ key: 'connection', filter: true }, { key: 'pattern' }],
    mousePads: [{ key: 'size' }, { key: 'surface' }],
};
export const specKeys = [...new Set(Object.values(specDefs).flat().map(def => def.key))];
/** Numeric value of a specification, or undefined when it is text or missing. */
export function specNumber(specs, key) {
    const raw = specs?.[key]?.trim();
    if (!raw || !/^\d+(\.\d+)?$/.test(raw))
        return undefined;
    return Number(raw);
}
const unitLabels = {
    gb: ['ГБ', 'ГБ', 'GB'], storage: ['ГБ', 'ГБ', 'GB'], inch: ['″', '″', '″'], hz: ['Гц', 'Гц', 'Hz'],
    kg: ['кг', 'кг', 'kg'], wh: ['Вт·ч', 'Вт·сағ', 'Wh'], mbs: ['МБ/с', 'МБ/с', 'MB/s'], tb: ['ТБ', 'ТБ', 'TB'],
    count: ['шт.', 'дана', 'pcs'], w: ['Вт', 'Вт', 'W'], mts: ['МТ/с', 'МТ/с', 'MT/s'], v: ['В', 'В', 'V'],
};
const languageIndex = { ru: 0, kk: 1, en: 2 };
/** Display text of a specification value in the interface language ("1 ТБ", "15,6″", "1,7 кг"). */
export function formatSpec(def, value, language) {
    if (value === undefined || value === '')
        return '—';
    const unit = def?.unit;
    if (!unit || !/^\d+(\.\d+)?$/.test(value.trim()))
        return value;
    const index = languageIndex[language] ?? 0;
    let number = Number(value);
    let label = unitLabels[unit][index];
    if (unit === 'storage' && number >= 1000 && number % 1000 === 0) {
        number /= 1000;
        label = unitLabels.tb[index];
    }
    const text = language === 'en' ? String(number) : String(number).replace('.', ',');
    return unit === 'inch' ? text + label : `${text} ${label}`;
}
export function specDef(category, key) {
    return specDefs[category]?.find(def => def.key === key);
}
/** Comparison groups: laptops and MacBooks are both portable computers and can be compared. */
export function compareGroup(category) {
    return category === 'macbooks' ? 'laptops' : category;
}
