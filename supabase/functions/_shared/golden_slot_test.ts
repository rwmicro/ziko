import { assertEquals } from "jsr:@std/assert@1";
import {
  formatShortFrenchDate,
  sanitizeAvailabilityResult,
  sanitizeGoldenSlotSelection,
} from "./golden_slot.ts";

Deno.test("sanitizeAvailabilityResult filters invalid times and days", () => {
  const res = sanitizeAvailabilityResult({
    plages: [
      { jour: "lun", debut: "19:00", fin: "22:00" },
      { jour: "mar", debut: "22:00", fin: "19:00" },
      { jour: "foo", debut: "10:00", fin: "12:00" },
      { jour: "sam", debut: "08:00", fin: "12:00" },
    ],
    a_preciser: "  Quels jours exactement ? ",
  });

  assertEquals(res.plages, [
    { jour: "lun", debut: "19:00", fin: "22:00" },
    { jour: "sam", debut: "08:00", fin: "12:00" },
  ]);
  assertEquals(res.a_preciser, "Quels jours exactement ?");
});

Deno.test("sanitizeGoldenSlotSelection enforces existing id, duration fit, and max 3", () => {
  const slots = [
    {
      slot_id: "c1",
      starts_at: "2026-12-15T12:00:00Z",
      ends_at: "2026-12-15T13:30:00Z",
      duration_minutes: 90,
      my_local_date: "2026-12-15",
      my_start: "13:00",
      my_end: "14:30",
      partner_local_date: "2026-12-15",
      partner_start: "19:00",
      partner_end: "20:30",
    },
    {
      slot_id: "c2",
      starts_at: "2026-12-17T11:30:00Z",
      ends_at: "2026-12-17T11:50:00Z",
      duration_minutes: 20,
      my_local_date: "2026-12-17",
      my_start: "12:30",
      my_end: "12:50",
      partner_local_date: "2026-12-17",
      partner_start: "18:30",
      partner_end: "18:50",
    },
    {
      slot_id: "c3",
      starts_at: "2026-12-19T09:00:00Z",
      ends_at: "2026-12-19T10:30:00Z",
      duration_minutes: 90,
      my_local_date: "2026-12-19",
      my_start: "10:00",
      my_end: "11:30",
      partner_local_date: "2026-12-19",
      partner_start: "16:00",
      partner_end: "17:30",
    },
  ];

  const sel = sanitizeGoldenSlotSelection({
    choix: [
      { id: "missing", duree_min: 30, raison: "Absent" },
      { id: "c2", duree_min: 30, raison: "Trop long" },
      { id: "c1", duree_min: 30, raison: "Votre horaire habituel." },
      { id: "c1", duree_min: 45, raison: "Doublon" },
      { id: "c2", duree_min: 15, raison: "Court mais pratique." },
      { id: "c3", duree_min: 45, raison: "Samedi matin." },
    ],
    conseil: null,
  }, slots);

  assertEquals(sel.choix, [
    { id: "c1", duree_min: 30, raison: "Votre horaire habituel." },
    { id: "c2", duree_min: 15, raison: "Court mais pratique." },
    { id: "c3", duree_min: 45, raison: "Samedi matin." },
  ]);
  assertEquals(sel.conseil, null);
});

Deno.test("formatShortFrenchDate formats ISO date", () => {
  assertEquals(formatShortFrenchDate("2026-12-15"), "mar 15 déc");
});
