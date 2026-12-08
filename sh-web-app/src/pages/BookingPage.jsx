import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router';
import { appointmentApi } from '../api/appointmentApi';
import { clinicApi } from '../api/clinicApi';
import { doctorApi } from '../api/doctorApi';
import { guardianshipApi } from '../api/guardianshipApi';
import { tokenStorage } from '../api/tokenStorage';
import { useAuth } from '../auth/AuthContext';
import ErrorMessage from '../components/ErrorMessage';
import TimeGrid from '../components/TimeGrid';
import {
  addDays, browserTimeZone, dayOfWeek, formatLongDate, formatTime, formatTimeRange, formatWeekRange, isSameDay,
  startOfWeek, toDateKey,
} from '../utils/dates';
import { doctorPath } from '../utils/doctors';
import { acceptedDependents, fullName } from '../utils/guardianships';
import { t } from '../i18n';

/**
 * A doctor's week of slots at one place, to book one: their own practice, or a clinic they work at
 * (?clinic={id} picks it). With ?appointment={id} it moves that appointment to another slot at the same place.
 * Guardians book for themselves or a dependent (?patient={id} picks one); patients under 18 cannot book.
 */
export default function BookingPage() {
  const { doctorId } = useParams();
  const [searchParams] = useSearchParams();
  const rescheduleId = searchParams.get('appointment');
  const [clinicId, setClinicId] = useState(searchParams.get('clinic'));
  const [clinics, setClinics] = useState([]);
  const navigate = useNavigate();
  const isOwnSchedule = doctorId === tokenStorage.getUserId();
  const { isMinor } = useAuth();
  const [dependents, setDependents] = useState([]);
  const [patientId, setPatientId] = useState(searchParams.get('patient') ?? '');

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

  // A guardian can book for the dependents they act for.
  useEffect(() => {
    if (rescheduleId || isMinor) return undefined;
    let current = true;
    guardianshipApi.getGuardianships()
      .then((loaded) => current && setDependents(acceptedDependents(loaded, tokenStorage.getUserId())))
      .catch(() => {});
    return () => {
      current = false;
    };
  }, [rescheduleId, isMinor]);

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
        : await appointmentApi.createAppointment({
          ...changes, doctorId, clinicId, specializationId: Number(specializationId), patientId: patientId || undefined,
        });
      const start = new Date(saved.startTime);
      // A dependent's appointment is in their calendar, not the guardian's own.
      const forDependent = saved.clientId !== tokenStorage.getUserId();
      navigate(`/appointments?view=week&date=${toDateKey(start)}${forDependent ? `&patient=${saved.clientId}` : ''}`, {
        state: {
          message: t(`${appointment ? 'Moved to' : 'Booked for'} {date}, {time}, with Dr. {name}${saved.clinicName ? ' at {clinic}' : ''}.`, {
            date: formatLongDate(start), time: formatTimeRange(start, new Date(saved.endTime)), name: saved.doctorName,
            clinic: saved.clinicName,
          }),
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
    return <section className="card"><p className="hint">{t("Loading the specialist's schedule…")}</p></section>;
  }

  const days = Array.from({ length: 7 }, (_, index) => addDays(weekStart, index));
  const items = (slots ?? []).map((slot) => {
    const start = new Date(slot.startTime);
    const end = new Date(slot.endTime);
    const isCurrent = appointment?.startTime === slot.startTime;
    const isSelected = selected?.startTime === slot.startTime;
    const bookable = slot.available && !isOwnSchedule;
    let label = formatTime(start);
    if (isCurrent) label = t('Current');
    else if (!slot.available) label = t('Booked');
    return {
      key: slot.startTime,
      start,
      end,
      label,
      title: `${formatTimeRange(start, end)}${slot.available ? '' : ` · ${t('booked')}`}`,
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
    ? t('Day off') : null);
  const isCurrentWeek = weekStart <= startOfWeek(new Date());
  const specialization = doctor.specializations.find((s) => String(s.id) === specializationId);

  return (
    <section className="card card-wide">
      <div className="card-header">
        <div>
          <h1>
            {isOwnSchedule
              ? t('Your schedule')
              : (
                <>
                  {appointment ? t('Reschedule with') : t('Book with')}{' '}
                  <Link to={doctorPath(doctorId)} className="heading-link">{t('Dr. {name}', { name: `${doctor.firstName} ${doctor.lastName}` })}</Link>
                </>
              )}
          </h1>
          <p className="hint hint-flush">
            {doctor.specializations.map((s) => t(s.name)).join(', ')} · {clinic ? `${clinic.clinicName}, ` : ''}
            {place.address.street} {place.address.houseNumber}, {place.address.city}
          </p>
        </div>
        <Link to={appointment ? '/appointments' : '/doctors'} className="button button-secondary">{t('Back')}</Link>
      </div>

      {clinics.length > 0 && (
        <div className="place-picker" role="group" aria-label={t('Where')}>
          {(appointment ? [clinic ?? null] : [null, ...clinics]).map((option) => (
            <button key={option?.clinicId ?? 'own'} type="button" aria-pressed={(option?.clinicId ?? null) === (clinicId ?? null)}
                    disabled={Boolean(appointment)} onClick={() => setClinicId(option?.clinicId ?? null)}>
              {option ? option.clinicName : t('Own practice')}
              <small>{option ? option.clinicAddress.city : doctor.address.city}</small>
            </button>
          ))}
        </div>
      )}

      <div className="calendar-nav">
        <button type="button" className="button button-secondary" onClick={() => setWeekStart(startOfWeek(new Date()))}>
          {t('This week')}
        </button>
        <div className="icon-buttons">
          <button type="button" className="icon-button" aria-label={t('Previous week')} disabled={isCurrentWeek}
                  onClick={() => setWeekStart(addDays(weekStart, -7))}>‹</button>
          <button type="button" className="icon-button" aria-label={t('Next week')}
                  onClick={() => setWeekStart(addDays(weekStart, 7))}>›</button>
        </div>
        <h2 className="calendar-title">{formatWeekRange(weekStart)}</h2>
        <div className="legend">
          <span className="legend-item legend-free">{t('Free')}</span>
          <span className="legend-item legend-taken">{t('Booked')}</span>
        </div>
      </div>
      {place.timeZone !== browserTimeZone && (
        <p className="hint hint-flush">
          {t('Times are in your time zone, {zone}. The specialist works {start} – {end} in {placeZone} there.', {
            zone: browserTimeZone, start: place.hours.start, end: place.hours.end, placeZone: place.timeZone,
          })}
        </p>
      )}

      <div className="booking-layout">
        <div>
          <TimeGrid days={days} items={items} dayNote={dayNote} />
          {slots?.length === 0 && <p className="empty-state">{t('No free slots this week. Try the next one.')}</p>}
          {!slots && <p className="hint">{t('Loading slots…')}</p>}
        </div>

        <aside className="booking-panel" ref={panelRef}>
          {isOwnSchedule ? (
            <p className="hint hint-flush">{t('This is your own schedule. Patients book these slots.')}</p>
          ) : isMinor && !appointment ? (
            <>
              <h2>{t('Ask your guardian to book')}</h2>
              <p className="hint hint-flush">{t('Patients under 18 cannot book appointments themselves. A guardian books for you.')}</p>
              <Link to="/guardians" className="button button-secondary">{t('My guardians')}</Link>
            </>
          ) : !selected ? (
            <>
              <h2>{t('Choose a time')}</h2>
              <p className="hint hint-flush">{t('Pick a free slot in the calendar.')}</p>
              <ErrorMessage error={error} />
            </>
          ) : (
            <form className="form" onSubmit={handleSubmit}>
              <h2>{formatLongDate(new Date(selected.startTime))}</h2>
              <p className="booking-time">{formatTimeRange(new Date(selected.startTime), new Date(selected.endTime))}</p>
              <p className="hint hint-flush">
                {clinic ? clinic.clinicName : t('Own practice')} · {place.address.street} {place.address.houseNumber},{' '}
                {place.address.city}
              </p>
              {dependents.length > 0 && (
                <label className="field">
                  <span className="field-label">{t('Patient')}</span>
                  <select className="field-input" value={patientId} onChange={(event) => setPatientId(event.target.value)}>
                    <option value="">{t('Myself')}</option>
                    {dependents.map((dependent) => (
                      <option key={dependent.id} value={dependent.id}>{fullName(dependent)}</option>
                    ))}
                  </select>
                </label>
              )}
              {appointment ? (
                <p className="hint hint-flush">{t(appointment.specializationName)}</p>
              ) : doctor.specializations.length > 1 ? (
                <label className="field">
                  <span className="field-label">{t('Specialization')}</span>
                  <select className="field-input" value={specializationId}
                          onChange={(event) => setSpecializationId(event.target.value)}>
                    {doctor.specializations.map((s) => <option key={s.id} value={s.id}>{t(s.name)}</option>)}
                  </select>
                </label>
              ) : (
                <p className="hint hint-flush">{specialization && t(specialization.name)}</p>
              )}
              <label className="field">
                <span className="field-label">{t('Notes for the specialist (optional)')}</span>
                <textarea className="field-input" rows={4} maxLength={1000} value={notes}
                          placeholder={t('Symptoms, questions, anything the specialist should know')}
                          onChange={(event) => setNotes(event.target.value)} />
              </label>
              <ErrorMessage error={error} />
              <div className="actions">
                <button type="submit" className="button" disabled={saving}>
                  {saving ? t('Saving…') : appointment ? t('Move appointment') : t('Book appointment')}
                </button>
                <button type="button" className="button button-secondary" disabled={saving}
                        onClick={() => setSelected(null)}>
                  {t('Cancel')}
                </button>
              </div>
            </form>
          )}
        </aside>
      </div>
    </section>
  );
}
