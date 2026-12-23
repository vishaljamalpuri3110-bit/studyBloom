-- Removes Coder Arena-only tables and unused FIRST_CODE_PASS badge (if unearned).
-- Applied as V9 to avoid colliding with a pre-existing V8 row in existing database histories.
--
-- DATA-LOSS WARNING: DROP TABLE permanently deletes all rows in coding_submissions and
-- coding_challenges. Back up/export any rows you need before running this against a
-- persistent database. Re-running the DDL from V6 only recreates empty tables and does
-- NOT restore deleted records.
--
-- Note: Do NOT modify historical V6; preserve earned FIRST_CODE_PASS rows in student_badges.

DROP TABLE IF EXISTS coding_submissions;
DROP TABLE IF EXISTS coding_challenges;

DELETE FROM badges
WHERE code = 'FIRST_CODE_PASS'
  AND NOT EXISTS (
      SELECT 1 FROM student_badges sb WHERE sb.badge_id = badges.id
  );
