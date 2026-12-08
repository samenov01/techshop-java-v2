// Ported from the TechShop mobile app (src/compatibility.ts).
// TechShop Compatibility Checker: an own rule engine over the stored specifications.
//
// It only claims what the data proves. Every check is "ok", "fail" or "unknown". The overall
// verdict is "incompatible" if any check fails, "insufficient" if a needed specification is
// missing, otherwise "compatible" — always worded as compatible *by the checked parameters*,
// because the processor, power supply, case, cooling and BIOS version are not in the catalog.
import { specNumber } from './specs.js';
const gen = (text) => Number(text?.match(/PCIe\s*(\d)(?:\.\d)?/i)?.[1] ?? NaN);
const lanes = (text) => Number(text?.match(/x(\d+)/i)?.[1] ?? NaN);
export function checkBuild(items) {
    const checks = [];
    const of = (category) => items.filter(item => item.product.category === category && item.quantity > 0);
    const boards = of('motherboards');
    const memory = of('ram');
    const drives = of('ssd');
    const cards = of('gpus');
    const laptops = [...of('laptops'), ...of('macbooks')];
    if (boards.length > 1)
        checks.push({ status: 'fail', code: 'oneBoard', params: { count: boards.length } });
    const board = boards[0];
    if (!board && (memory.length || cards.length) && !laptops.length) {
        checks.push({ status: 'unknown', code: 'needBoard', params: {} });
    }
    if (board) {
        const b = board.specs;
        // Memory: generation, module form factor, slot count and total capacity.
        if (memory.length) {
            const boardType = b.memoryType?.trim().toUpperCase();
            const slots = specNumber(b, 'memorySlots');
            const max = specNumber(b, 'maxMemory');
            let modules = 0;
            let total = 0;
            let complete = true;
            for (const item of memory) {
                const type = item.specs.memoryType?.trim().toUpperCase();
                const form = item.specs.formFactor?.trim().toUpperCase();
                const perKit = specNumber(item.specs, 'modules');
                const size = specNumber(item.specs, 'capacity');
                if (!type || !boardType)
                    checks.push({ status: 'unknown', code: 'ramTypeUnknown', params: { item: item.product.name } });
                else if (type !== boardType)
                    checks.push({ status: 'fail', code: 'ramType', params: { item: item.product.name, ram: type, board: boardType } });
                else
                    checks.push({ status: 'ok', code: 'ramTypeOk', params: { item: item.product.name, ram: type } });
                const boardForm = b.memoryFormFactor?.trim().toUpperCase();
                if (form && boardForm) {
                    checks.push(form === boardForm
                        ? { status: 'ok', code: 'ramFormOk', params: { form } }
                        : { status: 'fail', code: 'ramForm', params: { item: item.product.name, ram: form, board: boardForm } });
                }
                else
                    checks.push({ status: 'unknown', code: 'ramFormUnknown', params: { item: item.product.name } });
                if (perKit === undefined || size === undefined)
                    complete = false;
                modules += (perKit ?? 0) * item.quantity;
                total += (size ?? 0) * item.quantity;
            }
            if (slots === undefined || !complete)
                checks.push({ status: 'unknown', code: 'slotsUnknown', params: {} });
            else
                checks.push(modules <= slots
                    ? { status: 'ok', code: 'slotsOk', params: { modules, slots } }
                    : { status: 'fail', code: 'slots', params: { modules, slots } });
            if (max === undefined || !complete)
                checks.push({ status: 'unknown', code: 'capacityUnknown', params: {} });
            else
                checks.push(total <= max
                    ? { status: 'ok', code: 'capacityOk', params: { total, max } }
                    : { status: 'fail', code: 'capacity', params: { total, max } });
        }
        // Storage: SATA ports and M.2 slots, form factor and PCIe generation.
        if (drives.length) {
            const m2Slots = specNumber(b, 'm2Slots');
            const m2Forms = (b.m2FormFactors ?? '').split('/').map(v => v.trim()).filter(Boolean);
            const generations = [...(b.m2Interface ?? '').matchAll(/PCIe\s*(\d)/gi)].map(m => Number(m[1]));
            const boardM2Gen = generations.length ? Math.max(...generations) : NaN;
            let m2Used = 0;
            for (const item of drives) {
                const iface = item.specs.interface ?? '';
                const form = item.specs.formFactor ?? '';
                if (/SATA/i.test(iface) && !/M\.2/i.test(form)) {
                    checks.push(b.sata
                        ? { status: 'ok', code: 'sataOk', params: { item: item.product.name } }
                        : { status: 'unknown', code: 'sataUnknown', params: { item: item.product.name } });
                }
                else if (/M\.2/i.test(form)) {
                    m2Used += item.quantity;
                    const size = form.match(/M\.2\s*(\d{4,5})/i)?.[1];
                    if (!size || !m2Forms.length)
                        checks.push({ status: 'unknown', code: 'm2FormUnknown', params: { item: item.product.name } });
                    else
                        checks.push(m2Forms.includes(size)
                            ? { status: 'ok', code: 'm2FormOk', params: { item: item.product.name, size } }
                            : { status: 'fail', code: 'm2Form', params: { item: item.product.name, size, sizes: m2Forms.join('/') } });
                    const driveGen = gen(iface);
                    if (/NVMe|PCIe/i.test(iface + (item.specs.protocol ?? ''))) {
                        if (Number.isNaN(driveGen) || Number.isNaN(boardM2Gen))
                            checks.push({ status: 'unknown', code: 'pcieGenUnknown', params: { item: item.product.name } });
                        else
                            checks.push(driveGen <= boardM2Gen
                                ? { status: 'ok', code: 'nvmeOk', params: { item: item.product.name, gen: driveGen } }
                                : { status: 'ok', code: 'nvmeSlower', params: { item: item.product.name, gen: driveGen, slot: boardM2Gen } });
                    }
                }
                else
                    checks.push({ status: 'unknown', code: 'driveUnknown', params: { item: item.product.name } });
            }
            if (m2Used) {
                if (m2Slots === undefined)
                    checks.push({ status: 'unknown', code: 'm2SlotsUnknown', params: {} });
                else
                    checks.push(m2Used <= m2Slots
                        ? { status: 'ok', code: 'm2SlotsOk', params: { used: m2Used, slots: m2Slots } }
                        : { status: 'fail', code: 'm2Slots', params: { used: m2Used, slots: m2Slots } });
            }
        }
        // Graphics card: a physical x16 slot. Backward-compatible PCIe generations work.
        for (const item of cards) {
            const slot = b.pcie;
            const cardGen = gen(item.specs.interface);
            if (!slot)
                checks.push({ status: 'unknown', code: 'pcieUnknown', params: { item: item.product.name } });
            else if (lanes(slot) !== 16)
                checks.push({ status: 'fail', code: 'pcieSlot', params: { item: item.product.name, slot } });
            else if (!Number.isNaN(cardGen) && cardGen > gen(slot))
                checks.push({ status: 'ok', code: 'pcieSlower', params: { item: item.product.name, card: cardGen, slot: gen(slot) } });
            else
                checks.push({ status: 'ok', code: 'pcieOk', params: { item: item.product.name, slot } });
        }
        if (cards.reduce((sum, item) => sum + item.quantity, 0) > 1)
            checks.push({ status: 'unknown', code: 'multiGpu', params: {} });
    }
    // A laptop: only a drive upgrade can be checked against its storage slot.
    for (const laptop of laptops) {
        const slot = laptop.specs.storageSlot ?? '';
        for (const drive of drives) {
            if (!slot)
                checks.push({ status: 'unknown', code: 'laptopSlotUnknown', params: { item: laptop.product.name } });
            else if (/soldered|not user/i.test(slot))
                checks.push({ status: 'fail', code: 'laptopSoldered', params: { item: laptop.product.name } });
            else {
                const size = drive.specs.formFactor?.match(/M\.2\s*(\d{4,5})/i)?.[1];
                const ok = !!size && slot.includes(size) && /NVMe|PCIe/i.test(drive.specs.interface ?? '');
                checks.push(ok
                    ? { status: 'ok', code: 'laptopSlotOk', params: { item: laptop.product.name, drive: drive.product.name } }
                    : { status: 'fail', code: 'laptopSlot', params: { item: laptop.product.name, drive: drive.product.name, slot } });
            }
        }
        for (const item of [...memory, ...cards])
            checks.push({ status: 'fail', code: 'laptopUpgrade', params: { item: item.product.name } });
    }
    // Always outside the catalog data: stated, never assumed.
    if (cards.length) {
        const psu = Math.max(...cards.map(item => specNumber(item.specs, 'psu') ?? 0));
        checks.push({ status: 'unknown', code: 'psuUnknown', params: { watts: psu || '—' } });
        checks.push({ status: 'unknown', code: 'caseUnknown', params: { size: cards[0].specs.dimensions ?? '—' } });
    }
    if (board && (memory.length || drives.length || cards.length))
        checks.push({ status: 'unknown', code: 'cpuBiosUnknown', params: { socket: board.specs.socket ?? '—' } });
    const relevant = checks.filter(check => !['psuUnknown', 'caseUnknown', 'cpuBiosUnknown'].includes(check.code));
    const verdict = checks.some(check => check.status === 'fail') ? 'incompatible'
        : relevant.some(check => check.status === 'unknown') || !relevant.length ? 'insufficient' : 'compatible';
    return { verdict, checks };
}
/** Whether two products can work together, for recommendations ("compatible RAM for this board"). */
export function pairCompatible(a, b) {
    return checkBuild([{ ...a, quantity: 1 }, { ...b, quantity: 1 }]).verdict === 'compatible';
}
