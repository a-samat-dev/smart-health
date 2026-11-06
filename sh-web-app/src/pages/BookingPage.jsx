import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router';
import { appointmentApi } from '../api/appointmentApi';
import { clinicApi } from '../api/clinicApi';
import { doctorApi } from '../api/doctorApi';
import { tokenStorage } from '../api/tokenStorage';
import ErrorMessage from '../components/ErrorMessage';
import TimeGrid from '../components/TimeGrid';
import {
  addDays, browserTimeZone, dayOfWeek, formatLongDate, formatTime, formatTimeRange, formatWeekRange, isSameDay,
  startOfWeek, toDateKey,
} from '../utils/dates';
import { doctorPath } from '../utils/doctors';

/**
 * A doctor's week of slots at one place, to book one: their own practice, or a clinic they work at
 * (?clinic={id} picks it). With ?appointment={id} it moves that appointment to another slot at the same place.
 */
export default function BookingPage() {
  const { doctorId } = useParams();
  const [searchParams] = useSearchParams();
  const rescheduleId = searchParams.get('appointment');
  const [clinicId, setClinicId] = useState(searchParams.get('clinic'));
  const [clinics, setClinics] = useState([]);
  const navigate = useNavigate();
  const isOwnSchedule = doctorId === tokenStorage.getUserId();

  const [doctor, setDoctor] = useState(null);
  const [appointment, setAppointment] = useState(null);
  const [loadError, setLoadError] = useState(null);
  const [weekStart, setWeekStart] = useState(() => startOfWeek(new Date()));
  const [slots, setSlots] = useState(null);
  const [slotsVersion, setSlotsVersion] = useState(0);
  const [selected, setSelected] = useState(null);
  const [specializationId, setSpecializationId] = useState('');
  const [notes, setNotes] = useState('');
  const [error, setError] = useState(null);
  const [saving, setSaving] = useState(false);
  const panelRef = useRef(null);

  useEffect(() => {
    let current = true;
    Promise.all([doctorApi.getDoctor(doctorId), rescheduleId ? appointmentApi.getAppointment(rescheduleId) : null])
      .then(([loadedDoctor, loadedAppointment]) => {
        if (!current) return;
        setDoctor(loadedDoctor);
        setSpecializationId(String(loadedDoctor.specializations[0]?.id ?? ''));
        if (loadedAppointment) {
          setAppointment(loadedAppointment);
          // An appointment stays at its place when it moves.
          setClinicId(loadedAppointment.clinicId);
          setNotes(loadedAppointment.notes ?? '');
          setWeekStart(startOfWeek(new Date(loadedAppointment.startTime)));
        }
      })
      .catch((e) => current && setLoadError(e));
    return () => {
      current = false;
    };
  }, [doctorId, rescheduleId]);

  useEffect(() => {
    let current = true;
    clinicApi.getDoctorClinics(doctorId)
      .then((loaded) => current && setClinics(loaded.filter((membership) => membership.clinicStatus === 'ACTIVE')))
      .catch(() => {});
    return () => {
      current = false;
    };
  }, [doctorId]);

  // On narrow screens the panel is under the calendar, out of sight of the slot that was picked.
  useEffect(() => {
    if (selected) {
      panelRef.current?.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    }
  }, [selected]);

  useEffect(() => {
    let current = true;
    setSlots(null);
    setSelected(null);
    appointmentApi.getSlots(doctorId, weekStart, addDays(weekStart, 7), clinicId ?? undefined)
      .then((loaded) => current && setSlots(loaded))
      .catch((e) => current && setError(e));
    return () => {
      current = false;
    };
  }, [doctorId, clinicId, weekStart, slotsVersion]);

  async function handleSubmit(event) {
    event.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const changes = { startTime: selected.startTime, notes: notes.trim() || null };
      const saved = appointment
        ? await appointmentApi.updateAppointment(appointment.id, changes)
        : await appointmentApi.createAppointment({ ...changes, doctorId, clinicId, specializationId: Number(specializationId) });
      const start = new Date(saved.startTime);
      navigate(`/appointments?view=week&date=${toDateKey(start)}`, {
        state: {
          message: `${appointment ? 'Moved to' : 'Booked for'} ${formatLongDate(start)}, `
            + `${formatTimeRange(start, new Date(saved.endTime))}, with Dr. ${saved.doctorName}`
            + `${saved.clinicName ? ` at ${saved.clinicName}` : ''}.`,
        },
      });
    } catch (e) {
      setError(e);
      setSaving(false);
      // Someone else booked the slot first: show the week as it is now.
      if (e.status === 409) {
        setSelected(null);
        setSlotsVersion((version) => version + 1);
      }
    }
  }

  if (loadError) {
    return <section className="card"><ErrorMessage error={loadError} /></section>;
  }
  if (!doctor) {
    return <section className="card"><p className="hint">Loading the doctor's schedule…</p></section>;
  }

  const days = Array.from({ length: 7 }, (_, index) => addDays(weekStart, index));
  const items = (slots ?? []).map((slot) => {
    const start = new Date(slot.startTime);
    const end = new Date(slot.endTime);
    const isCurrent = appointment?.startTime === slot.startTime;
    const isSelected = selected?.startTime === slot.startTime;
    const bookable = slot.available && !isOwnSchedule;
    let label = formatTime(start);
    if (isCurrent) label = 'Current';
    else if (!slot.available) label = 'Booked';
    return {
      key: slot.startTime,
      start,
      end,
      label,
      title: `${formatTimeRange(start, end)}${slot.available ? '' : ' · booked'}`,
      className: ['slot', isSelected && 'is-selected', isCurrent && 'is-current', !slot.available && 'is-taken']
        .filter(Boolean).join(' '),
      onClick: bookable ? () => setSelected(slot) : undefined,
    };
  });
  const clinic = clinics.find((membership) => membership.clinicId === clinicId);
  // The place's own hours and time zone: the clinic's, or the doctor's practice.
  const place = clinic
    ? { daysOff: clinic.daysOff, timeZone: clinic.timeZone, hours: clinic.workingHours, address: clinic.clinicAddress }
    : { daysOff: doctor.daysOff, timeZone: doctor.timeZone, hours: doctor.workingHours, address: doctor.address };
  const dayNote = (day) => (place.daysOff.includes(dayOfWeek(day)) && !items.some((item) => isSameDay(item.start, day))
    ? 'Day off' : null);
  const isCurrentWeek = weekStart <= startOfWeek(new Date());
  const specialization = doctor.specializations.find((s) => String(s.id) === specializationId);

  return (
    <section className="card card-wide">
      <div className="card-header">
        <div>
          <h1>
            {isOwnSchedule
              ? 'Your schedule'
              : (
                <>
                  {appointment ? 'Reschedule with' : 'Book'}{' '}
                  <Link to={doctorPath(doctorId)} className="heading-link">Dr. {doctor.firstName} {doctor.lastName}</Link>
                </>
              )}
          </h1>
          <p className="hint hint-flush">
            {doctor.specializations.map((s) => s.name).join(', ')} · {clinic ? `${clinic.clinicName}, ` : ''}
            {place.address.street} {place.address.houseNumber}, {place.address.city}
          </p>
        </div>
        <Link to={appointment ? '/appointments' : '/doctors'} className="button button-secondary">Back</Link>
      </div>

      {clinics.length > 0 && (
        <div className="place-picker" role="group" aria-label="Where">
          {(appointment ? [clinic ?? null] : [null, ...clinics]).map((option) => (
            <button key={option?.clinicId ?? 'own'} type="button" aria-pressed={(option?.clinicId ?? null) === (clinicId ?? null)}
                    disabled={Boolean(appointment)} onClick={() => setClinicId(option?.clinicId ?? null)}>
              {option ? option.clinicName : 'Own practice'}
              <small>{option ? option.clinicAddress.city : doctor.address.city}</small>
            </button>
          ))}
        </div>
      )}

      <div className="calendar-nav">
        <button type="button" className="button button-secondary" onClick={() => setWeekStart(startOfWeek(new Date()))}>
          This week
        </button>
        <div className="icon-buttons">
          <button type="button" className="icon-button" aria-label="Previous week" disabled={isCurrentWeek}
                  onClick={() => setWeekStart(addDays(weekStart, -7))}>‹</button>
          <button type="button" className="icon-button" aria-label="Next week"
                  onClick={() => setWeekStart(addDays(weekStart, 7))}>›</button>
        </div>
        <h2 className="calendar-title">{formatWeekRange(weekStart)}</h2>
        <div className="legend">
          <span className="legend-item legend-free">Free</span>
          <span className="legend-item legend-taken">Booked</span>
        </div>
      </div>
      {place.timeZone !== browserTimeZone && (
        <p className="hint hint-flush">
          Times are in your time zone, {browserTimeZone}. The doctor works {place.hours.start} –{' '}
          {place.hours.end} in {place.timeZone} there.
        </p>
      )}

      <div className="booking-layout">
        <div>
          <TimeGrid days={days} items={items} dayNote={dayNote} />
          {slots?.length === 0 && <p className="empty-state">No free slots this week. Try the next one.</p>}
          {!slots && <p className="hint">Loading slots…</p>}
        </div>

        <aside className="booking-panel" ref={panelRef}>
          {isOwnSchedule ? (
            <p className="hint hint-flush">This is your own schedule. Patients book these slots.</p>
          ) : !selected ? (
            <>
              <h2>Choose a time</h2>
              <p className="hint hint-flush">Pick a free slot in the calendar.</p>
              <ErrorMessage error={error} />
            </>
          ) : (
            <form className="form" onSubmit={handleSubmit}>
              <h2>{formatLongDate(new Date(selected.startTime))}</h2>
              <p className="booking-time">{formatTimeRange(new Date(selected.startTime), new Date(selected.endTime))}</p>
              <p className="hint hint-flush">
                {clinic ? clinic.clinicName : 'Own practice'} · {place.address.street} {place.address.houseNumber},{' '}
                {place.address.city}
              </p>
              {appointment ? (
                <p className="hint hint-flush">{appointment.specializationName}</p>
              ) : doctor.specializations.length > 1 ? (
                <label className="field">
                  <span className="field-label">Specialization</span>
                  <select className="field-input" value={specializationId}
                          onChange={(event) => setSpecializationId(event.target.value)}>
                    {doctor.specializations.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
                  </select>
                </label>
              ) : (
                <p className="hint hint-flush">{specialization?.name}</p>
              )}
              <label className="field">
                <span className="field-label">Notes for the doctor (optional)</span>
                <textarea className="field-input" rows={4} maxLength={1000} value={notes}
                          placeholder="Symptoms, questions, anything the doctor should know"
                          onChange={(event) => setNotes(event.target.value)} />
              </label>
              <ErrorMessage error={error} />
              <div className="actions">
                <button type="submit" className="button" disabled={saving}>
                  {saving ? 'Saving…' : appointment ? 'Move appointment' : 'Book appointment'}
                </button>
                <button type="button" className="button button-secondary" disabled={saving}
                        onClick={() => setSelected(null)}>
                  Cancel
                </button>
              </div>
            </form>
          )}
        </aside>
      </div>
    </section>
  );
}
