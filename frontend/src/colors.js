// One colour per source, by rank. Highlights use the light tint, swatches the solid colour.
const PALETTE = [
  { solid: '#d1495b', tint: '#f8d3d8' },
  { solid: '#2e86ab', tint: '#cfe6f1' },
  { solid: '#e09f3e', tint: '#f7e3c2' },
  { solid: '#3b8b5a', tint: '#d2eadb' },
  { solid: '#7b5ea7', tint: '#e2d9ef' },
  { solid: '#c0603b', tint: '#f2d9cd' },
  { solid: '#1f9e93', tint: '#cbece9' },
  { solid: '#8a7d2b', tint: '#ebe6c6' },
];

export function sourceColor(rank) {
  return PALETTE[(rank - 1) % PALETTE.length];
}
