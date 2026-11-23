import assert from 'node:assert/strict';
import { test } from 'node:test';
import { acceptedDependents, age, asDependent } from '../src/utils/guardianships.js';

const person = (id) => ({ id, firstName: 'Dana', lastName: 'Omarova' });

test('splits guardianships by side and keeps only accepted dependents', () => {
  const rows = [
    { id: '1', guardian: person('me'), dependent: person('a'), status: 'ACCEPTED' },
    { id: '2', guardian: person('me'), dependent: person('b'), status: 'PENDING' },
    { id: '3', guardian: person('g'), dependent: person('me'), status: 'PENDING' },
  ];
  assert.deepEqual(acceptedDependents(rows, 'me').map((dependent) => dependent.id), ['a']);
  assert.deepEqual(asDependent(rows, 'me').map((item) => item.id), ['3']);
});

test('counts full years, a birthday not yet reached this year included', () => {
  const today = new Date(2026, 10, 23);
  assert.equal(age('2014-11-23', today), 12);
  assert.equal(age('2014-11-24', today), 11);
  assert.equal(age('2014-01-01', today), 12);
});
