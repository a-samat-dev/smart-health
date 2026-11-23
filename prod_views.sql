CREATE OR REPLACE VIEW ytd_readings AS  SELECT sum(hourly_reading.average_value) AS value,
    custom_meter.account_id
   FROM (hourly_reading
     JOIN custom_meter ON ((hourly_reading.custom_meter_id = custom_meter.id)))
  WHERE (date_part('year'::text, hourly_reading.hour) = date_part('year'::text, now()))
  GROUP BY custom_meter.account_id;
CREATE OR REPLACE VIEW ytd_readings_energy_unit AS  SELECT sum(hourly_reading.average_value) AS value,
    custom_meter.energy_unit_id,
    custom_meter.account_id
   FROM (hourly_reading
     JOIN custom_meter ON ((hourly_reading.custom_meter_id = custom_meter.id)))
  WHERE (date_part('year'::text, hourly_reading.hour) = date_part('year'::text, now()))
  GROUP BY custom_meter.energy_unit_id, custom_meter.account_id;
