export function percentageSplit(total: bigint, weights: Map<string, bigint>) {
  const parts = [...weights];
  if (
    !parts.length ||
    parts.some(([, w]) => w <= 0n) ||
    parts.reduce((s, [, w]) => s + w, 0n) !== 10000n
  )
    return null;
  const result = new Map(parts.map(([id, w]) => [id, (total * w) / 10000n]));
  let remaining = total - [...result.values()].reduce((a, b) => a + b, 0n);
  parts.sort(([a, x], [b, y]) => {
    const ax = (total * x) % 10000n,
      by = (total * y) % 10000n;
    return ax === by ? (a < b ? -1 : 1) : ax > by ? -1 : 1;
  });
  for (const [id] of parts) {
    if (remaining === 0n) break;
    result.set(id, result.get(id)! + 1n);
    remaining--;
  }
  return result;
}
