-- Preserve existing threshold values while allowing organizer-written requirements.
ALTER TABLE post MODIFY COLUMN threshold VARCHAR(80) NULL;
