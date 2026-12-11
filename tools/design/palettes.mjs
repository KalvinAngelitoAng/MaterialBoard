// Usage (from the repo root):  npm i --no-save @material/material-color-utilities@0.3.0 && node tools/design/palettes.mjs
// prints the NamedPalette(...) entries of design/tokens/.../Palettes.kt.
// Builds the fixed 36-role hex tables of design/tokens from materialBoard's 19-role tables (kept exactly) plus
// Material Color Utilities (HCT) for the roles Board did not have. Keqing's extras come from Archive (M3 baseline).
import {Hct, TonalPalette, argbFromHex, hexFromArgb} from '@material/material-color-utilities';
const B19 = ['primary','onPrimary','primaryContainer','onPrimaryContainer','secondary','secondaryContainer','onSecondaryContainer',
 'tertiaryContainer','onTertiaryContainer','surface','surfaceContainerLowest','surfaceContainerLow','surfaceContainer',
 'surfaceContainerHigh','surfaceContainerHighest','onSurface','onSurfaceVariant','outline','outlineVariant'];
export const ROLES = ['primary','onPrimary','primaryContainer','onPrimaryContainer','inversePrimary','secondary','onSecondary',
 'secondaryContainer','onSecondaryContainer','tertiary','onTertiary','tertiaryContainer','onTertiaryContainer','background',
 'onBackground','surface','onSurface','surfaceVariant','onSurfaceVariant','surfaceTint','inverseSurface','inverseOnSurface',
 'error','onError','errorContainer','onErrorContainer','outline','outlineVariant','scrim','surfaceBright','surfaceDim',
 'surfaceContainerLowest','surfaceContainerLow','surfaceContainer','surfaceContainerHigh','surfaceContainerHighest'];
const H = s => s.toUpperCase();
const hx = a => H(hexFromArgb(a).slice(1));
const pal = (hex, chroma) => { const h = Hct.fromInt(argbFromHex(hex)); return TonalPalette.fromHueAndChroma(h.hue, chroma ?? h.chroma); };
const board = {
 ink:['Biru tinta','3E5F90 FFFFFF D5E3FF 001B3C 545F71 D8E3F8 111C2B FFDBCF 380D00 F9F9FF FFFFFF F3F3FA EDEDF4 E7E8EE E2E2E9 191C20 43474E 74777F C4C6CF','A7C8FF 003060 244776 D5E3FF BCC7DC 3D4758 D8E3F8 7B2E0E FFDBCF 111318 0C0E13 191C20 1D2024 282A2F 33353A E2E2E9 C4C6CF 8E9099 43474E'],
 keqing:['Ungu Keqing','6A4CA8 FFFFFF EADDFF 24005B 625B71 E9DEF8 1F1A2B FFD8E4 3B0A1F FEF7FF FFFFFF F8F2FA F2ECF6 ECE6F0 E6E0EA 1D1B20 49454F 7A757F CAC4D0','D1BCFF 3B1D74 52368F EADDFF CCC2DC 4A4458 E9DEF8 6E2F48 FFD8E4 141218 0F0D13 1D1B20 211F26 2B2930 36343B E6E0E9 CAC4CF 948F99 49454F'],
 teal:['Teal','006A6A FFFFFF 9CF1F0 002020 4A6363 CCE8E7 051F1F D3E4FF 041C35 F4FBFA FFFFFF EFF5F4 E9EFEE E3E9E8 DDE4E3 161D1D 3F4948 6F7979 BEC9C8','80D5D4 003737 004F4F 9CF1F0 B0CCCB 324B4B CCE8E7 334863 D3E4FF 0E1514 090F0F 161D1D 1A2121 252B2B 2F3636 DDE4E3 BEC9C8 889392 3F4948'],
 olive:['Zaitun','4C662B FFFFFF CDEDA3 102000 586249 DCE7C8 151E0B BCECE7 00201E F9FAEF FFFFFF F3F4E9 EEEFE3 E8E9DE E2E3D8 1A1C16 44483D 75796C C5C8BA','B1D18A 1F3701 354E16 CDEDA3 BFCBAD 404A33 DCE7C8 1F4E4B BCECE7 12140E 0C0F09 1A1C16 1E201A 282B24 33362E E2E3D8 C5C8BA 8F9285 44483D'],
 brick:['Bata','8F4C38 FFFFFF FFDBD1 3A0B01 77574E FFDBD1 2C150F F5E1A7 231B00 FFF8F6 FFFFFF FFF1ED FCEAE5 F7E4E0 F1DFDA 231917 53433F 85736E D8C2BC','FFB5A0 561F0F 723523 FFDBD1 E7BDB2 5D3F36 FFDBD1 544600 F5E1A7 1A110F 140C0A 231917 271D1B 322825 3D3230 F1DFDA D8C2BC A08C87 53433F'],
 graphite:['Grafit','46464F FFFFFF E3E1EC 1A1B23 5E5E66 E3E1EC 1A1B23 FFDAD6 410002 FBF8FF FFFFFF F5F2FA EFEDF4 E9E7EE E4E1E9 1B1B21 46464F 777680 C7C5D0','C6C5D0 2F3038 46464F E3E1EC C7C5D0 46464F E3E1EC 93000A FFDAD6 131318 0E0E13 1B1B21 1F1F25 2A292F 35343A E4E1E9 C7C5D0 918F9A 46464F'],
};
const ERR = { light:{error:'B3261E',onError:'FFFFFF',errorContainer:'F9DEDC',onErrorContainer:'410E0B'},
              dark:{error:'F2B8B5',onError:'601410',errorContainer:'8C1D18',onErrorContainer:'F9DEDC'} };
// Archive's Keqing (Material 3 baseline), the source of Keqing's extra roles
const KEQ = { light:{inversePrimary:'D1BCFF',onSecondary:'FFFFFF',tertiary:'7D5260',onTertiary:'FFFFFF',surfaceVariant:'E7E0EB',inverseSurface:'322F35',inverseOnSurface:'F5EFF7',surfaceBright:'FEF7FF',surfaceDim:'DED8E1'},
              dark:{inversePrimary:'6A4CA8',onSecondary:'332D41',tertiary:'EFB8C8',onTertiary:'492532',surfaceVariant:'49454F',inverseSurface:'E6E0E9',inverseOnSurface:'322F35',surfaceBright:'3B383E',surfaceDim:'141218'} };
function full(id, l19, d19) {
  const L = Object.fromEntries(B19.map((r,i)=>[r,l19.split(' ')[i]])), D = Object.fromEntries(B19.map((r,i)=>[r,d19.split(' ')[i]]));
  const S = pal(L.secondary), T = pal(L.tertiaryContainer, 24), N = pal(L.onSurface), NV = pal(L.outline);
  const ext = id === 'keqing' ? KEQ : {
    light:{inversePrimary:D.primary,onSecondary:hx(S.tone(100)),tertiary:hx(T.tone(40)),onTertiary:hx(T.tone(100)),surfaceVariant:hx(NV.tone(90)),
           inverseSurface:hx(N.tone(20)),inverseOnSurface:hx(N.tone(95)),surfaceBright:L.surface,surfaceDim:hx(N.tone(87))},
    dark:{inversePrimary:L.primary,onSecondary:hx(S.tone(20)),tertiary:hx(T.tone(80)),onTertiary:hx(T.tone(20)),surfaceVariant:L.onSurfaceVariant,
          inverseSurface:L.surfaceContainerHighest,inverseOnSurface:hx(N.tone(20)),surfaceBright:hx(N.tone(24)),surfaceDim:D.surface} };
  const mk = (X, e, err) => ({...X, ...e, ...err, background:X.surface, onBackground:X.onSurface, surfaceTint:X.primary, scrim:'000000'});
  return { light: mk(L, ext.light, ERR.light), dark: mk(D, ext.dark, ERR.dark) };
}
// Merah arsip (Archive only until now): built from its seed with the same tone map as every other palette.
function fromSeed(seed) {
  const h = Hct.fromInt(argbFromHex(seed));
  const P = TonalPalette.fromHueAndChroma(h.hue, Math.max(h.chroma, 48)), S = TonalPalette.fromHueAndChroma(h.hue, 16),
        T = TonalPalette.fromHueAndChroma((h.hue + 60) % 360, 24), N = TonalPalette.fromHueAndChroma(h.hue, 4),
        NV = TonalPalette.fromHueAndChroma(h.hue, 8);
  const t = (p, x) => hx(p.tone(x));
  const light = {primary:t(P,40),onPrimary:t(P,100),primaryContainer:t(P,90),onPrimaryContainer:t(P,10),inversePrimary:t(P,80),
    secondary:t(S,40),onSecondary:t(S,100),secondaryContainer:t(S,90),onSecondaryContainer:t(S,10),
    tertiary:t(T,40),onTertiary:t(T,100),tertiaryContainer:t(T,90),onTertiaryContainer:t(T,10),
    surface:t(N,98),onSurface:t(N,10),surfaceVariant:t(NV,90),onSurfaceVariant:t(NV,30),inverseSurface:t(N,20),inverseOnSurface:t(N,95),
    outline:t(NV,50),outlineVariant:t(NV,80),surfaceBright:t(N,98),surfaceDim:t(N,87),surfaceContainerLowest:t(N,100),
    surfaceContainerLow:t(N,96),surfaceContainer:t(N,94),surfaceContainerHigh:t(N,92),surfaceContainerHighest:t(N,90), ...ERR.light};
  const dark = {primary:t(P,80),onPrimary:t(P,20),primaryContainer:t(P,30),onPrimaryContainer:t(P,90),inversePrimary:t(P,40),
    secondary:t(S,80),onSecondary:t(S,20),secondaryContainer:t(S,30),onSecondaryContainer:t(S,90),
    tertiary:t(T,80),onTertiary:t(T,20),tertiaryContainer:t(T,30),onTertiaryContainer:t(T,90),
    surface:t(N,6),onSurface:t(N,90),surfaceVariant:t(NV,30),onSurfaceVariant:t(NV,80),inverseSurface:t(N,90),inverseOnSurface:t(N,20),
    outline:t(NV,60),outlineVariant:t(NV,30),surfaceBright:t(N,24),surfaceDim:t(N,6),surfaceContainerLowest:t(N,4),
    surfaceContainerLow:t(N,10),surfaceContainer:t(N,12),surfaceContainerHigh:t(N,17),surfaceContainerHighest:t(N,22), ...ERR.dark};
  const fin = X => ({...X, background:X.surface, onBackground:X.onSurface, surfaceTint:X.primary, scrim:'000000'});
  return { light: fin(light), dark: fin(dark) };
}
const out = [];
const ids = { ink:['tinta'], keqing:[], teal:[], olive:['zaitun'], brick:['bata'], graphite:['grafit'], merah:[] };
const all = Object.fromEntries(Object.entries(board).map(([id,[label,l,d]])=>[id,{label,...full(id,l,d)}]));
all.merah = { label:'Merah arsip', ...fromSeed('990000') };
const row = X => ROLES.map(r => { if (!X[r]) throw new Error('missing '+r); return X[r]; });
const chunk = a => [0,9,18,27].map(i=>a.slice(i,i+9).join(' ')).join('\n            ');
for (const [id, p] of Object.entries(all)) {
  out.push(`    NamedPalette("${id}", "${p.label}", aliases = listOf(${ids[id].map(a=>`"${a}"`).join(', ')}),
        light = """${chunk(row(p.light))}""",
        dark = """${chunk(row(p.dark))}"""),`);
}
console.log(out.join('\n'));
