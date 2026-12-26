// Packs the logo library into app/src/main/assets/logos.bin. Run it only to change the library,
// and commit what it writes:
//
//   node android/tools/pack-logos.mjs
//
// It needs curl, tar and Playwright's Chromium, which draws the multi-colour logos.
//
// The file: "QLG1", the index's length (4 bytes), the gzipped index, then gzipped blocks of logos.
// The index is tab separated: the block count, one line per block (offset, length), then one line
// per logo (key, title, colour or "-", flags, block, offset, length).
// A logo starts with its kind: F filled paths, S stroked paths, R a picture, M a one-colour picture.
import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { gzipSync } from 'node:zlib';
import { createRequire } from 'node:module';

// Pinned, so the same script always packs the same logos.
const SOURCES = [
  { name: 'simple-icons', version: '16.41.0', integrity: 'sha512-29nOUWjDlGmcPn2IOPbYRsvDDPnQgtI3WHv2Fm/BD4eVe8rtdf+h07v4rAEco0B/jx9H3vsFjPbKZzrbzs/xbQ==', licence: 'CC0 1.0', home: 'https://simpleicons.org' },
  { name: '@iconify-json/logos', version: '1.2.21', integrity: 'sha512-iGTg0qaVfEvrmz7Cml9zDlv8S5wSOjn9Jg4MoTml9o/GKpMDbeF/tgtbPfR7/0UhzMnBfmmiKeyG6hlR3KpaaA==', licence: 'CC0 1.0', home: 'https://github.com/gilbarbara/logos' },
  { name: '@iconify-json/fa7-brands', version: '1.2.4', integrity: 'sha512-60acXyxhQl1lddBH5YGzfQLkzlP9jqNcblFmgel7lJpgsVx/4QmrXAL90ARb8XhHX7dFMGRDmlqER9mq8aaz2g==', licence: 'CC BY 4.0', home: 'https://fontawesome.com' },
  { name: '@iconify-json/cib', version: '1.2.3', integrity: 'sha512-MMvRXVTHt82z3bYN19JDAjv/X8OBNC/1B3I334SV/1nyhdPeeyvJZVoI1cGuNqYznBjMnWxKPtIhhiVgGQ1CzQ==', licence: 'CC0 1.0', home: 'https://coreui.io/icons' },
  { name: '@iconify-json/bxl', version: '1.2.4', integrity: 'sha512-R6gVQSxB1+XeVClK7KdACnk1SfP8xiAu6LHuKZmp6Ro5zwMQbpe9vFBv30F6eHMDL8lZ7eXuac5SRJ9C8DKehQ==', licence: 'MIT', home: 'https://boxicons.com' },
  { name: '@iconify-json/arcticons', version: '1.2.64', integrity: 'sha512-scUW1yr0RhsIz8RpyiNe50KwAsLiLXZ9Ssi3saLE0Nn6mEvQtRKMcunO0iEZBsckfzZH18WXYm7rw7/5dxvnlg==', licence: 'CC BY-SA 4.0', home: 'https://arcticons.com' },
];

const PICTURE = 96; // px, enough for a 30dp mark on the densest screens
const BLOCK = 128; // logos per gzipped block

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const work = mkdtempSync(join(tmpdir(), 'qashy-logos-'));

function fetchPackage(source) {
  const base = source.name.split('/').pop();
  const url = `https://registry.npmjs.org/${source.name}/-/${base}-${source.version}.tgz`;
  const file = join(work, `${base}.tgz`);
  execFileSync('curl', ['-sSfL', '--retry', '3', '-o', file, url]);
  const found = 'sha512-' + createHash('sha512').update(readFileSync(file)).digest('base64');
  if (found !== source.integrity) throw new Error(`${source.name}: the download does not match its pinned hash`);
  const out = join(work, base);
  execFileSync('mkdir', ['-p', out]);
  execFileSync('tar', ['-xzf', file, '-C', out]);
  return join(out, 'package');
}

const json = (path) => JSON.parse(readFileSync(path, 'utf8'));

/** One key per brand, however each set spells its name and variants. */
const norm = (s) => s.toLowerCase().replace(/\+/g, 'plus').replace(/\./g, 'dot').replace(/&/g, 'and').replace(/[^a-z0-9]/g, '');
const VARIANT = /-(alt|icon|logo|wordmark|horizontal|vertical|square|circle|color|colored|light|dark|outline|fill|filled|solid|original|plain|line|\d+)(-\d+)?$/;
function stem(name) {
  let n = name;
  while (VARIANT.test(n) && n.replace(VARIANT, '') !== '') n = n.replace(VARIANT, '');
  return n;
}
// Words that capitalising a file name gets wrong.
const WORDS = {
  ai: 'AI', api: 'API', aws: 'AWS', css: 'CSS', html: 'HTML', ibm: 'IBM', linkedin: 'LinkedIn', onedrive: 'OneDrive',
  openai: 'OpenAI', openaichatgpt: 'OpenAI ChatGPT', paypal: 'PayPal', ui: 'UI', youtube: 'YouTube',
};
const titled = (name) => name.split('-').map((w) => WORDS[w] ?? w.charAt(0).toUpperCase() + w.slice(1)).join(' ');

// --- Paths ---------------------------------------------------------------------------------------

const COUNTS = { m: 2, l: 2, h: 1, v: 1, c: 6, s: 4, q: 4, t: 2, a: 7, z: 0 };

/** Rewrites path data with every number set apart, which any parser can read. */
function clean(d) {
  let at = 0;
  let out = '';
  const skip = () => { while (at < d.length && /[\s,]/.test(d[at])) at++; };
  const number = () => {
    skip();
    const found = /^[+-]?(\d+\.?\d*|\.\d+)([eE][+-]?\d+)?/.exec(d.slice(at, at + 40));
    if (!found) throw new Error('bad number in path: ' + d.slice(at, at + 20));
    at += found[0].length;
    return String(Math.round(Number(found[0]) * 1000) / 1000);
  };
  const flag = () => {
    skip();
    const c = d[at++];
    if (c !== '0' && c !== '1') throw new Error('bad arc flag');
    return c;
  };
  let command = '';
  for (;;) {
    skip();
    if (at >= d.length) return out;
    if (/[a-zA-Z]/.test(d[at])) command = d[at++];
    else if (!command) throw new Error('path without a command');
    const count = COUNTS[command.toLowerCase()];
    if (count === undefined) throw new Error('unknown path command ' + command);
    const args = [];
    for (let i = 0; i < count; i++) args.push(command.toLowerCase() === 'a' && (i === 3 || i === 4) ? flag() : number());
    out += command + args.join(' ');
    if (count === 0) command = '';
    // Extra pairs after a move are lines.
    else if (command === 'm') command = 'l';
    else if (command === 'M') command = 'L';
  }
}

const IDENTITY = [1, 0, 0, 1, 0, 0];
const multiply = (m, n) => [
  m[0] * n[0] + m[2] * n[1], m[1] * n[0] + m[3] * n[1],
  m[0] * n[2] + m[2] * n[3], m[1] * n[2] + m[3] * n[3],
  m[0] * n[4] + m[2] * n[5] + m[4], m[1] * n[4] + m[3] * n[5] + m[5],
];
function matrixOf(transform) {
  let m = IDENTITY;
  for (const [, kind, list] of (transform || '').matchAll(/(\w+)\(([^)]*)\)/g)) {
    const v = list.trim().split(/[\s,]+/).map(Number);
    if (kind === 'matrix') m = multiply(m, v);
    else if (kind === 'translate') m = multiply(m, [1, 0, 0, 1, v[0], v[1] || 0]);
    else if (kind === 'scale') m = multiply(m, [v[0], 0, 0, v.length > 1 ? v[1] : v[0], 0, 0]);
    else if (kind === 'rotate') {
      const r = (v[0] * Math.PI) / 180;
      const [cx, cy] = [v[1] || 0, v[2] || 0];
      m = multiply(m, [1, 0, 0, 1, cx, cy]);
      m = multiply(m, [Math.cos(r), Math.sin(r), -Math.sin(r), Math.cos(r), 0, 0]);
      m = multiply(m, [1, 0, 0, 1, -cx, -cy]);
    } else throw new Error('unknown transform ' + kind);
  }
  return m;
}

function shapeOf(tag, a) {
  const n = (key, or = 0) => (a[key] === undefined ? or : Number(a[key]));
  if (tag === 'path') return a.d;
  if (tag === 'circle' || tag === 'ellipse') {
    const rx = tag === 'circle' ? n('r') : n('rx');
    const ry = tag === 'circle' ? n('r') : n('ry');
    return `M${n('cx') - rx} ${n('cy')}a${rx} ${ry} 0 1 0 ${2 * rx} 0a${rx} ${ry} 0 1 0 ${-2 * rx} 0Z`;
  }
  if (tag === 'rect') {
    const [x, y, w, h] = [n('x'), n('y'), n('width'), n('height')];
    const rx = Math.min(w / 2, n('rx', n('ry')));
    const ry = Math.min(h / 2, n('ry', n('rx')));
    if (!rx || !ry) return `M${x} ${y}h${w}v${h}h${-w}Z`;
    const arc = (dx, dy) => `a${rx} ${ry} 0 0 1 ${dx} ${dy}`;
    return `M${x + rx} ${y}h${w - 2 * rx}${arc(rx, ry)}v${h - 2 * ry}${arc(-rx, ry)}h${2 * rx - w}${arc(-rx, -ry)}v${2 * ry - h}${arc(rx, -ry)}Z`;
  }
  if (tag === 'line') return `M${n('x1')} ${n('y1')}L${n('x2')} ${n('y2')}`;
  if (tag === 'polyline' || tag === 'polygon') return 'M' + a.points.trim() + (tag === 'polygon' ? 'Z' : '');
  throw new Error('unknown element ' + tag);
}

/** The body of a line icon as one line per path: "s" or "f", an optional matrix, "|", the data. */
function strokes(body) {
  const tags = [...body.matchAll(/<(\/?)([a-zA-Z]+)((?:\s+[a-zA-Z:-]+="[^"]*")*)\s*(\/?)>/g)].map(([, close, tag, attrs, self]) => ({
    close: close === '/',
    tag,
    self: self === '/',
    attrs: Object.fromEntries([...attrs.matchAll(/([a-zA-Z:-]+)="([^"]*)"/g)].map(([, k, v]) => [k, v])),
  }));
  const byId = new Map(tags.filter((t) => t.attrs.id && !t.close).map((t) => [t.attrs.id, t]));
  const lines = [];
  const stack = [{ fill: undefined, stroke: undefined, matrix: IDENTITY, hidden: false }];
  const inherit = (from, attrs) => ({
    fill: attrs.fill ?? from.fill,
    stroke: attrs.stroke ?? from.stroke,
    matrix: attrs.transform ? multiply(from.matrix, matrixOf(attrs.transform)) : from.matrix,
    hidden: from.hidden,
  });
  const draw = (tag, state) => {
    const d = clean(shapeOf(tag.tag, tag.attrs));
    const m = state.matrix === IDENTITY ? '' : ' ' + state.matrix.map((v) => Math.round(v * 10000) / 10000).join(',');
    const filled = state.fill !== 'none';
    const stroked = state.stroke !== undefined && state.stroke !== 'none';
    if (stroked) lines.push(`s${m}|${d}`);
    if (filled) lines.push(`f${m}|${d}`);
  };
  for (const tag of tags) {
    if (tag.close) {
      if (tag.tag === 'g' || tag.tag === 'defs') stack.pop();
      continue;
    }
    const state = inherit(stack[stack.length - 1], tag.attrs);
    if (tag.tag === 'g' || tag.tag === 'defs') {
      if (!tag.self) stack.push({ ...state, hidden: state.hidden || tag.tag === 'defs' });
    } else if (!state.hidden) {
      if (tag.tag === 'use') {
        const target = byId.get((tag.attrs.href || tag.attrs['xlink:href']).slice(1));
        draw(target, inherit(state, target.attrs));
      } else draw(tag, state);
    }
  }
  return lines.join('\n');
}

/** A set of flat, one-colour paths: all of them as one. */
function filled(body) {
  const ds = [...body.matchAll(/\sd="([^"]*)"/g)].map((m) => clean(m[1]));
  if (ds.length === 0 || /<(rect|circle|ellipse|g)\b/.test(body)) return null;
  return ds.join('');
}

// --- Pictures ------------------------------------------------------------------------------------

/** Draws each multi-colour logo once, and notes its main colour, and whether it is one or dark. */
async function draw(svgs) {
  const require = createRequire(import.meta.url);
  const { chromium } = require('playwright');
  const browser = await chromium.launch();
  const page = await browser.newPage();
  const out = [];
  for (let i = 0; i < svgs.length; i += 50) {
    out.push(...await page.evaluate(async ({ batch, size }) => Promise.all(batch.map(async (svg) => {
      const image = new Image();
      image.src = 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(svg);
      await image.decode();
      const canvas = document.createElement('canvas');
      canvas.width = canvas.height = size;
      const pen = canvas.getContext('2d');
      const scale = Math.min(size / image.width, size / image.height);
      pen.drawImage(image, (size - image.width * scale) / 2, (size - image.height * scale) / 2, image.width * scale, image.height * scale);
      const pixels = pen.getImageData(0, 0, size, size).data;
      const buckets = new Map();
      let solid = 0;
      let light = 0;
      for (let p = 0; p < pixels.length; p += 4) {
        if (pixels[p + 3] < 200) continue;
        const [r, g, b] = [pixels[p], pixels[p + 1], pixels[p + 2]];
        solid++;
        light += (r * 299 + g * 587 + b * 114) / 1000;
        const key = ((r >> 5) << 6) | ((g >> 5) << 3) | (b >> 5);
        const bucket = buckets.get(key) || { n: 0, r: 0, g: 0, b: 0 };
        bucket.n++; bucket.r += r; bucket.g += g; bucket.b += b;
        buckets.set(key, bucket);
      }
      const sorted = [...buckets.values()].sort((x, y) => y.n - x.n)
        .map((x) => ({ n: x.n, rgb: [x.r / x.n, x.g / x.n, x.b / x.n] }));
      const vivid = sorted.find((x) => x.n > solid * 0.08 && Math.max(...x.rgb) - Math.min(...x.rgb) > 60);
      const main = (vivid || sorted[0])?.rgb || [128, 128, 128];
      const one = sorted.length > 0 && sorted.filter((x) => Math.hypot(...x.rgb.map((v, c) => v - sorted[0].rgb[c])) < 40)
        .reduce((a, x) => a + x.n, 0) > solid * 0.97;
      const data = canvas.toDataURL('image/webp', 0.8).split(',')[1];
      return {
        data,
        hex: main.map((v) => Math.round(v).toString(16).padStart(2, '0')).join(''),
        one,
        dark: solid > 0 && light / solid < 60,
      };
    })), { batch: svgs.slice(i, i + 50), size: PICTURE }));
  }
  await browser.close();
  return out;
}

// --- Gathering -----------------------------------------------------------------------------------

const paths = Object.fromEntries(SOURCES.map((s) => [s.name, fetchPackage(s)]));
const set = (name) => {
  const data = json(join(paths[name], 'icons.json'));
  return Object.entries(data.icons)
    .filter(([, icon]) => !icon.hidden)
    .map(([key, icon]) => ({ key, body: icon.body, width: icon.width ?? data.width ?? 16, height: icon.height ?? data.height ?? 16 }));
};

/** key -> logo. The first set to name a brand wins. */
const logos = new Map();
const taken = new Set();

const simpleData = json(join(paths['simple-icons'], 'data', 'simple-icons.json'));
const simple = Array.isArray(simpleData) ? simpleData : simpleData.icons;
const slugOf = (title) => title.toLowerCase()
  .replace(/\+/g, 'plus').replace(/\./g, 'dot').replace(/&/g, 'and')
  .replace(/đ/g, 'd').replace(/ħ/g, 'h').replace(/ı/g, 'i').replace(/ĸ/g, 'k').replace(/ŀ/g, 'l').replace(/ł/g, 'l').replace(/ß/g, 'ss').replace(/ŧ/g, 't')
  .normalize('NFD').replace(/[^a-z0-9]/g, '');
for (const icon of simple) {
  const slug = icon.slug || slugOf(icon.title);
  const svg = readFileSync(join(paths['simple-icons'], 'icons', `${slug}.svg`), 'utf8');
  logos.set(slug, { title: icon.title, hex: icon.hex.toLowerCase(), flags: '', record: Buffer.from(`F24 24\n${clean(/\sd="([^"]*)"/.exec(svg)[1])}`) });
  taken.add(slug);
  taken.add(norm(icon.title));
}

/** Picks one variant per brand not yet taken: the square mark where there is one. */
function fresh(entries, rename = (k) => k) {
  const best = new Map();
  for (const entry of entries) {
    const name = stem(rename(entry.key));
    const key = norm(name);
    if (!key || taken.has(key)) continue;
    const rank = entry.key.endsWith('-icon') ? 0 : entry.key === name ? 1 : 2;
    const held = best.get(key);
    if (!held || rank < held.rank) best.set(key, { ...entry, name, rank });
  }
  for (const key of best.keys()) taken.add(key);
  return best;
}

const coloured = fresh(set('@iconify-json/logos'));
const drawn = await draw([...coloured.values()].map((e) =>
  `<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="${e.width}" height="${e.height}" viewBox="0 0 ${e.width} ${e.height}">${e.body}</svg>`));
[...coloured].forEach(([key, entry], i) => {
  const picture = drawn[i];
  logos.set(key, {
    title: titled(entry.name), hex: picture.hex, flags: picture.dark ? 'd' : '',
    record: Buffer.concat([Buffer.from(picture.one ? 'M' : 'R'), Buffer.from(picture.data, 'base64')]),
  });
});

for (const [name, rename] of [['@iconify-json/fa7-brands'], ['@iconify-json/cib'], ['@iconify-json/bxl', (k) => k.replace(/^bxl-/, '')]]) {
  for (const [key, entry] of fresh(set(name), rename)) {
    const d = filled(entry.body);
    if (d === null) taken.delete(key);
    else logos.set(key, { title: titled(entry.name), hex: '-', flags: '', record: Buffer.from(`F${entry.width} ${entry.height}\n${d}`) });
  }
}

for (const [key, entry] of fresh(set('@iconify-json/arcticons'))) {
  logos.set(key, { title: titled(entry.name), hex: '-', flags: '', record: Buffer.from(`S${entry.width} ${entry.height}\n${strokes(entry.body)}`) });
}

// --- Writing -------------------------------------------------------------------------------------

const sorted = [...logos].sort((a, b) => (a[0] < b[0] ? -1 : 1));
const blocks = [];
const lines = [];
for (let i = 0; i < sorted.length; i += BLOCK) {
  let offset = 0;
  const parts = [];
  for (const [key, logo] of sorted.slice(i, i + BLOCK)) {
    lines.push([key, logo.title.replace(/[\t\n]/g, ' '), logo.hex, logo.flags, blocks.length, offset, logo.record.length].join('\t'));
    parts.push(logo.record);
    offset += logo.record.length;
  }
  blocks.push(gzipSync(Buffer.concat(parts), { level: 9 }));
}
let at = 0;
const table = blocks.map((b) => {
  const line = `${at}\t${b.length}`;
  at += b.length;
  return line;
});
const index = gzipSync(Buffer.from([String(blocks.length), ...table, ...lines].join('\n')), { level: 9 });
const length = Buffer.alloc(4);
length.writeUInt32BE(index.length);
const file = Buffer.concat([Buffer.from('QLG1'), length, index, ...blocks]);
writeFileSync(join(root, 'app/src/main/assets/logos.bin'), file);

writeFileSync(join(root, 'app/src/main/assets/licenses/logos.txt'), [
  'The logo library is put together from the sets below. Their logos are converted to a compact form',
  'for this app, so the line icons from Arcticons are shared here under CC BY-SA 4.0 as well.',
  'All logos and brand names remain the trademarks of their owners.',
  '',
  ...SOURCES.map((s) => `${s.name} ${s.version}: ${s.licence}, ${s.home}`),
  '',
  'CC BY 4.0: https://creativecommons.org/licenses/by/4.0/',
  'CC BY-SA 4.0: https://creativecommons.org/licenses/by-sa/4.0/',
  'Boxicons, MIT: Copyright (c) Aniket Suvarna. Permission is hereby granted, free of charge, to any',
  'person obtaining a copy of this software and associated documentation files, to deal in the',
  'software without restriction, subject to the above copyright notice and this permission notice',
  'being included in all copies or substantial portions of the software. The software is provided',
  '"as is", without warranty of any kind.',
  '',
].join('\n'));

rmSync(work, { recursive: true, force: true });
const count = (test) => sorted.filter(([, l]) => test(l)).length;
console.log(`${sorted.length} logos, ${count((l) => l.hex !== '-')} with a colour, ${(file.length / 1e6).toFixed(1)} MB`);
