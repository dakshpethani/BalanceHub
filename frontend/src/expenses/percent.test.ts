import { expect, test } from "vitest";
import { percentageSplit } from "./percent";

test("percentage splits allocate leftover paise by remainder then UUID", () => {
  const split = percentageSplit(
    103n,
    new Map([
      ["b", 2500n],
      ["a", 2500n],
      ["c", 5000n],
    ]),
  );
  expect(split?.get("a")).toBe(26n);
  expect(split?.get("b")).toBe(26n);
  expect(split?.get("c")).toBe(51n);
  expect(
    percentageSplit(
      1n,
      new Map([
        ["b", 5000n],
        ["a", 5000n],
      ]),
    )?.get("a"),
  ).toBe(1n);
  expect(percentageSplit(100n, new Map([["a", 9999n]]))).toBeNull();
});
