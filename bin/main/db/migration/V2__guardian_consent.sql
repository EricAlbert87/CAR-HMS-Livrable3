ALTER TABLE members
    ADD COLUMN guardian_name TEXT,
    ADD COLUMN guardian_accepted_at TIMESTAMPTZ,
    ADD CONSTRAINT member_guardian_consent_pair
        CHECK ((guardian_name IS NULL) = (guardian_accepted_at IS NULL));
