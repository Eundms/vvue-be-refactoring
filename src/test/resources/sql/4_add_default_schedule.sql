INSERT INTO  testvvue.schedule (date_type, repeat_cycle, schedule_date, schedule_name, married_id) VALUES
("NORMAL", "YEARLY", "2024-01-01", "신년여행", 1),
("NORMAL", "MONTHLY", "2024-08-08", "매달 저녁 약속", 1),
("NORMAL", "NONREPEAT", "1990-12-08", "남편생일", 1);

INSERT INTO schedule_rule(schedule_id, rule_position, effective_from, effective_until, frequency)
SELECT id, 0, schedule_date, repeat_through, repeat_cycle FROM schedule WHERE repeat_cycle <> 'NONREPEAT';
INSERT INTO schedule_occurrence(married_id,source_schedule_id,series_id,original_date,visit_date,status)
SELECT married_id,id,id,schedule_date,schedule_date,'ACTIVE' FROM schedule;
