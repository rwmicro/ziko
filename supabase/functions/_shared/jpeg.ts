// Nettoie une photo JPEG sans la redessiner : on ne recopie que ce qui sert à l'afficher. La position GPS, les
// commentaires, les vignettes et tout ce qui est collé après la fin de l'image disparaissent ; de l'EXIF, seul le sens
// de la photo reste. Une image trop grande,
// abîmée, ou d'un autre format est refusée, avant qu'un téléphone n'ait à la décoder.

/** L'app envoie au plus 1600 px de côté. */
export const MAX_SIDE = 2048;
/** Très au-dessus d'une photo de 1600 px compressée par l'app. */
export const MAX_PHOTO_BYTES = 5 * 1024 * 1024;
/** Une photo progressive compte une dizaine de passes ; des milliers servent à bloquer le décodeur. */
const MAX_SCANS = 40;
/** Le profil de couleurs (Display P3 sur iPhone) tient en quelques kilo-octets. */
const MAX_ICC_BYTES = 64 * 1024;

export class PhotoError extends Error {}

export interface CleanPhoto {
  bytes: Uint8Array<ArrayBuffer>;
  width: number;
  height: number;
}

const SOI = 0xd8, EOI = 0xd9, SOS = 0xda, APP0 = 0xe0, APP1 = 0xe1, APP2 = 0xe2, APP14 = 0xee;
/** Tables et réglages nécessaires au décodage : DHT, DQT, DRI. */
const TABLES = new Set([0xc4, 0xdb, 0xdd]);
/** Baseline, étendu et progressif : les seuls que les téléphones savent lire. */
const FRAMES = new Set([0xc0, 0xc1, 0xc2]);

export function cleanJpeg(input: Uint8Array): CleanPhoto {
  if (input.length > MAX_PHOTO_BYTES) throw new PhotoError("photo trop lourde");
  if (input.length < 4 || input[0] !== 0xff || input[1] !== SOI) throw new PhotoError("pas un JPEG");
  const kept: Uint8Array[] = [input.subarray(0, 2)];
  let at = 2, scans = 0, icc = 0;
  let turned = false;
  let size: { width: number; height: number } | null = null;

  for (;;) {
    if (input[at] !== 0xff) throw new PhotoError("JPEG abîmé");
    while (input[at] === 0xff) at++; // des 0xff de remplissage peuvent précéder un marqueur
    const marker = input[at++];
    if (marker === undefined) throw new PhotoError("JPEG coupé");
    if (marker === EOI) break;

    const length = (input[at] << 8) | input[at + 1];
    const end = at + length;
    if (!(length >= 2) || end > input.length) throw new PhotoError("JPEG coupé");
    const data = input.subarray(at + 2, end);

    if (FRAMES.has(marker)) {
      if (size) throw new PhotoError("plusieurs images");
      size = frameSize(data);
    } else if (marker === SOS) {
      if (!size) throw new PhotoError("JPEG abîmé");
      if (++scans > MAX_SCANS) throw new PhotoError("trop de passes");
      const next = scanEnd(input, end);
      kept.push(Uint8Array.of(0xff, marker), input.subarray(at, next));
      at = next;
      continue;
    } else if (marker === APP2 && startsWith(data, "ICC_PROFILE\0")) {
      icc += data.length;
      if (icc > MAX_ICC_BYTES) throw new PhotoError("profil de couleurs trop lourd");
    } else if (!TABLES.has(marker) && !isHeader(marker, data)) {
      if (marker < APP0) throw new PhotoError("JPEG non pris en charge");
      if (marker === APP1 && !turned) {
        const orientation = orientationOf(data);
        turned = orientation > 1;
        if (turned) kept.push(orientationOnly(orientation));
      }
      at = end; // EXIF, XMP, commentaire… : laissé de côté
      continue;
    }
    kept.push(Uint8Array.of(0xff, marker), input.subarray(at, end));
    at = end;
  }

  if (!size || scans === 0) throw new PhotoError("JPEG vide");
  kept.push(Uint8Array.of(0xff, EOI));
  return { bytes: join(kept), ...size };
}

/** Dans quel sens tenir la photo (1 à 8, 1 si rien n'est dit) : la seule chose utile de l'EXIF. */
function orientationOf(data: Uint8Array): number {
  if (!startsWith(data, "Exif\0\0") || data.length < 16) return 1;
  const tiff = new DataView(data.buffer, data.byteOffset + 6, data.length - 6);
  const little = tiff.getUint16(0) === 0x4949;
  const start = tiff.getUint32(4, little);
  if (start + 2 > tiff.byteLength) return 1;
  const count = tiff.getUint16(start, little);
  for (let i = 0; i < count; i++) {
    const entry = start + 2 + i * 12;
    if (entry + 12 > tiff.byteLength) return 1;
    if (tiff.getUint16(entry, little) !== 0x0112) continue;
    const value = tiff.getUint16(entry + 8, little);
    return value >= 1 && value <= 8 ? value : 1;
  }
  return 1;
}

/** Un EXIF neuf qui ne contient que l'orientation. */
function orientationOnly(value: number): Uint8Array {
  // deno-fmt-ignore
  return Uint8Array.of(
    0xff, APP1, 0, 34, 0x45, 0x78, 0x69, 0x66, 0, 0, // « Exif »
    0x4d, 0x4d, 0, 0x2a, 0, 0, 0, 8, // en-tête TIFF, gros-boutiste
    0, 1, 0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, value, 0, 0, 0, 0, 0, 0,
  );
}

/** L'en-tête JFIF, sans vignette, et celui d'Adobe, qui dit comment lire les couleurs. */
function isHeader(marker: number, data: Uint8Array): boolean {
  return (marker === APP0 && data.length === 14 && startsWith(data, "JFIF\0")) ||
    (marker === APP14 && data.length === 12 && startsWith(data, "Adobe"));
}

function frameSize(data: Uint8Array): { width: number; height: number } {
  if (data.length < 6) throw new PhotoError("JPEG coupé");
  const height = (data[1] << 8) | data[2];
  const width = (data[3] << 8) | data[4];
  const colors = data[5];
  if (data[0] !== 8 || (colors !== 1 && colors !== 3)) throw new PhotoError("JPEG non pris en charge");
  if (width === 0 || height === 0 || width > MAX_SIDE || height > MAX_SIDE) throw new PhotoError("photo trop grande");
  return { width, height };
}

/** Où finissent les données d'une passe : au prochain vrai marqueur (ni 0xff échappé, ni marqueur de reprise). */
function scanEnd(input: Uint8Array, from: number): number {
  for (let i = from; i + 1 < input.length; i++) {
    if (input[i] !== 0xff) continue;
    const next = input[i + 1];
    if (next !== 0 && next !== 0xff && !(next >= 0xd0 && next <= 0xd7)) return i;
  }
  throw new PhotoError("JPEG coupé");
}

function startsWith(data: Uint8Array, text: string): boolean {
  return data.length >= text.length && [...text].every((c, i) => data[i] === c.charCodeAt(0));
}

function join(parts: Uint8Array[]): Uint8Array<ArrayBuffer> {
  const out = new Uint8Array(parts.reduce((sum, p) => sum + p.length, 0));
  let at = 0;
  for (const p of parts) {
    out.set(p, at);
    at += p.length;
  }
  return out;
}
