-- Auto-cleanup of orphan assets: when an asset is no longer referenced by any
-- card/person/media/school, orphan_since is set; the asset is deleted after
-- cleanup.asset-orphan-ttl-days (nightly job). Re-attaching clears the flag.
ALTER TABLE assets ADD COLUMN orphan_since TIMESTAMP;
