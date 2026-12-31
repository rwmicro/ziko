import assert from "node:assert/strict";
import { cleanJpeg, MAX_PHOTO_BYTES, PhotoError } from "./jpeg.ts";

const text = (s: string) => [...s].map((c) => c.charCodeAt(0));
const segment = (marker: number, data: number[]) => {
  const length = data.length + 2;
  return [0xff, marker, length >> 8, length & 0xff, ...data];
};
const frame = (width: number, height: number, marker = 0xc0) =>
  segment(marker, [8, height >> 8, height & 0xff, width >> 8, width & 0xff, 1, 1, 0x11, 0]);
/** Une passe, avec un 0xff échappé et un marqueur de reprise dans ses données. */
const scan = [...segment(0xda, [1, 1, 0, 0, 63, 0]), 0x12, 0xff, 0x00, 0x34, 0xff, 0xd0, 0x56];
const tables = [...segment(0xdb, [0, ...Array(64).fill(1)]), ...segment(0xc4, [0, ...Array(16).fill(0)])];
const jpeg = (...parts: number[][]) => Uint8Array.from([0xff, 0xd8, ...parts.flat(), 0xff, 0xd9]);
const has = (bytes: Uint8Array, s: string) => new TextDecoder("latin1").decode(bytes).includes(s);

Deno.test("une photo déjà propre ressort identique", () => {
  const photo = jpeg(segment(0xe0, [...text("JFIF\0"), 1, 1, 0, 0, 1, 0, 1, 0, 0]), tables, frame(1600, 1200), scan);
  const clean = cleanJpeg(photo);
  assert.deepEqual(clean.bytes, photo);
  assert.equal(clean.width, 1600);
  assert.equal(clean.height, 1200);
});

Deno.test("la position GPS, les commentaires et les données cachées disparaissent", () => {
  const photo = jpeg(
    segment(0xe1, text("Exif\0\0GPS-secret")),
    segment(0xe1, text("http://ns.adobe.com/xap/1.0/ XMP-secret")),
    segment(0xe0, text("JFXX\0vignette-secret")),
    segment(0xed, text("Photoshop-secret")),
    segment(0xfe, text("<script>secret</script>")),
    tables,
    frame(800, 600),
    scan,
  );
  const clean = cleanJpeg(Uint8Array.from([...photo, ...text("PK\x03\x04 zip-secret")])).bytes;
  assert.ok(!has(clean, "secret"));
  assert.deepEqual(clean, jpeg(tables, frame(800, 600), scan));
});

Deno.test("le profil de couleurs reste, sauf s'il est démesuré", () => {
  const icc = segment(0xe2, text("ICC_PROFILE\0\x01\x01Display P3"));
  assert.ok(has(cleanJpeg(jpeg(icc, tables, frame(10, 10), scan)).bytes, "Display P3"));
  const huge = segment(0xe2, [...text("ICC_PROFILE\0"), ...Array(40_000).fill(0)]);
  assert.throws(() => cleanJpeg(jpeg(huge, huge, tables, frame(10, 10), scan)), PhotoError);
});

Deno.test("une image aux dimensions géantes est refusée", () => {
  for (const [w, h] of [[65_000, 65_000], [2049, 10], [10, 2049], [0, 10], [10, 0]]) {
    assert.throws(() => cleanJpeg(jpeg(tables, frame(w, h), scan)), PhotoError);
  }
});

Deno.test("deux tailles dans le même fichier, ou des centaines de passes : refusé", () => {
  assert.throws(() => cleanJpeg(jpeg(tables, frame(10, 10), frame(60_000, 60_000), scan)), PhotoError);
  assert.throws(() => cleanJpeg(jpeg(tables, frame(10, 10, 0xc2), ...Array(200).fill(scan))), PhotoError);
});

Deno.test("un autre format, un fichier vide ou trop lourd est refusé", () => {
  const png = [0x89, ...text("PNG\r\n")];
  const others = [[], text("GIF89a"), text("<svg onload=alert(1)>"), png, [0xff, 0xd8, 0xff, 0xd9]];
  for (const other of others) assert.throws(() => cleanJpeg(Uint8Array.from(other)), PhotoError);
  assert.throws(() => cleanJpeg(new Uint8Array(MAX_PHOTO_BYTES + 1)), PhotoError);
});

Deno.test("une photo coupée n'importe où est refusée, sans jamais planter", () => {
  const photo = jpeg(segment(0xe1, text("Exif\0\0x")), tables, frame(800, 600), scan);
  for (let n = 0; n < photo.length; n++) {
    assert.throws(() => cleanJpeg(photo.subarray(0, n)), PhotoError, `coupée à ${n}`);
  }
});

Deno.test("de l'EXIF, il ne reste que le sens de la photo", () => {
  const little = [0x49, 0x49, 0x2a, 0, 8, 0, 0, 0];
  const maker = [0x0f, 0x01, 2, 0, 4, 0, 0, 0, ...text("GPS!")];
  const turned = [0x12, 0x01, 3, 0, 1, 0, 0, 0, 6, 0, 0, 0];
  const exif = segment(0xe1, [...text("Exif\0\0"), ...little, 2, 0, ...maker, ...turned, 0, 0, 0, 0, ...text("GPS!")]);
  const clean = cleanJpeg(jpeg(exif, tables, frame(10, 10), scan)).bytes;
  assert.ok(!has(clean, "GPS!"));
  assert.equal(clean.length, jpeg(tables, frame(10, 10), scan).length + 36);
  assert.deepEqual(cleanJpeg(clean).bytes, clean); // relu, le sens est le même
  // Un EXIF menteur (adresse hors du fichier, milliers d'entrées) est simplement ignoré.
  for (const lie of [[0xff, 0xff, 0xff, 0x7f, 1, 0], [8, 0, 0, 0, 0xff, 0xff]]) {
    const bad = segment(0xe1, [...text("Exif\0\0"), 0x49, 0x49, 0x2a, 0, ...lie, 0, 0, 0, 0]);
    assert.deepEqual(cleanJpeg(jpeg(bad, tables, frame(10, 10), scan)).bytes, jpeg(tables, frame(10, 10), scan));
  }
});
