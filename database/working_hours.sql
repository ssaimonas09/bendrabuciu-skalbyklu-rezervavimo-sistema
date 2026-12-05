ALTER TABLE dormitories
    DROP CONSTRAINT IF EXISTS working_hours_whole_minutes,
    ADD CONSTRAINT working_hours_whole_minutes CHECK (
        EXTRACT(SECOND FROM opens_at) = 0 AND EXTRACT(SECOND FROM closes_at) = 0
    );
