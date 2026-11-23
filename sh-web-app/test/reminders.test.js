import assert from 'node:assert/strict';
import { test } from 'node:test';
import { groupReminders, localDateTimeInput, reminderValues } from '../src/utils/reminders.js';

test('groups all loaded pages by appointment, with a personal group', () => {
  const rows = [{ id: '1', appointmentId: 'a' }, { id: '2', appointmentId: null }, { id: '3', appointmentId: 'a' }];
  const groups = groupReminders(rows);
  assert.equal(groups.length, 2);
  assert.deepEqual(groups[0].notifications.map((item) => item.id), ['1', '3']);
  assert.equal(groups[1].appointmentId, null);
});

test('single and repeating submissions include the right range and preserve an edited appointment', () => {
  const form = { title: ' Walk ', message: ' Outdoors ', when: '2032-01-01T10:00', repeat: '0', until: '', appointmentId: 'a' };
  assert.equal(reminderValues(form).repeatUntil, undefined);
  assert.equal(reminderValues(form).title, 'Walk');
  const repeating = reminderValues({ ...form, repeat: '7', until: '2032-02-01' });
  assert.equal(repeating.repeatEveryDays, 7);
  assert.equal(repeating.repeatUntil, '2032-02-01');
  const edit = reminderValues({ ...form, repeat: '7', until: '2032-02-01' }, { appointmentId: 'original' });
  assert.equal(edit.appointmentId, 'original');
  assert.equal(edit.repeatUntil, undefined);
});

test('rejects reversed ranges and past times before sending a request', () => {
  const form = { title: 'Walk', message: 'Outside', when: '2032-01-01T10:00', repeat: '1', until: '2031-12-31' };
  assert.throws(() => reminderValues(form), /Дата окончания повторов/);
  assert.throws(() => reminderValues({ ...form, when: '2020-01-01T10:00' }), /в будущем/);
});

test('date-time inputs use local components rather than accidentally shifting dates through UTC', () => {
  const local = new Date(2032, 0, 2, 9, 30);
  assert.equal(localDateTimeInput(local.toISOString()), '2032-01-02T09:30');
});
