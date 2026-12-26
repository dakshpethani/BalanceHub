export function paise(text: string) {
  if (!/^\d{1,7}(?:\.\d{1,2})?$/.test(text)) return null;
  const [whole, frac = ""] = text.split(".");
  const amount = BigInt(whole!) * 100n + BigInt(frac.padEnd(2, "0"));
  return amount > 0n && amount <= 100000000n ? amount : null;
}

export function rupees(value: bigint) {
  return (
    "₹" +
    (value / 100n).toLocaleString("en-IN") +
    "." +
    (value % 100n).toString().padStart(2, "0")
  );
}

export function equalSplit(total: bigint, ids: string[]) {
  const count = BigInt(ids.length);
  if (!count || total < count || new Set(ids).size !== ids.length) return null;
  return new Map(
    [...ids]
      .sort()
      .map((id, i) => [
        id,
        total / count + (BigInt(i) < total % count ? 1n : 0n),
      ]),
  );
}
