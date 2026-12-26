import { it, expect } from "vitest";
import { paise, rupees, equalSplit } from "./money";

it("handles whole rupees, paise and the product cap exactly", () => {
  expect(paise("1")).toBe(100n);
  expect(paise("0.01")).toBe(1n);
  expect(paise("10.1")).toBe(1010n);
  expect(paise("1000000")).toBe(100000000n);
  expect(rupees(100000000n)).toBe("₹10,00,000.00");
});
it("rejects malformed and out-of-range inputs", () => {
  for (const text of [
    "",
    "0",
    "-1",
    "1e3",
    "1.234",
    "1000000.01",
    "1,000",
    " 2",
  ])
    expect(paise(text)).toBeNull();
});
it("assigns remainders in stable ID order without changing selection order", () => {
  const ids = ["c", "a", "b"];
  expect([...equalSplit(10001n, ids)!]).toEqual([
    ["a", 3334n],
    ["b", 3334n],
    ["c", 3333n],
  ]);
  expect(ids).toEqual(["c", "a", "b"]);
  expect(equalSplit(2n, ids)).toBeNull();
  expect(equalSplit(5n, ["a", "a"])).toBeNull();
});

it("conserves integer paise at every supported group size", () => {
  for (let size = 2; size <= 51; size++) {
    const ids = Array.from({ length: size }, (_, index) =>
      String(index).padStart(2, "0"),
    );
    for (const total of [
      BigInt(size),
      BigInt(size + 1),
      100000000n,
      1234567n,
    ]) {
      const split = equalSplit(total, [...ids].reverse())!;
      expect([...split.values()].reduce((sum, value) => sum + value, 0n)).toBe(
        total,
      );
      expect([...split.keys()]).toEqual(ids);
      expect([...split.values()].every((value) => value > 0n)).toBe(true);
      expect(equalSplit(total, ids)).toEqual(split);
    }
  }
});
