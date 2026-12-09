import assert from 'node:assert/strict';
import { test } from 'node:test';
import { MAX_QUESTION_LENGTH, afterAnswer, movedToTop, questionToSend } from '../src/utils/chat.js';

test('sends a trimmed question, and nothing blank or too long', () => {
  assert.equal(questionToSend('  What did my doctor say?\n'), 'What did my doctor say?');
  assert.equal(questionToSend('   \n'), null);
  assert.equal(questionToSend('x'.repeat(MAX_QUESTION_LENGTH)), 'x'.repeat(MAX_QUESTION_LENGTH));
  assert.equal(questionToSend('x'.repeat(MAX_QUESTION_LENGTH + 1)), null);
});

test('moves an answered conversation to the top, adding a new one', () => {
  const a = { id: 'a' };
  const b = { id: 'b' };
  const changedB = { id: 'b', title: 'Changed' };
  assert.deepEqual(movedToTop([a, b], changedB), [changedB, a]);
  assert.deepEqual(movedToTop([a], b), [b, a]);
});

test('titles a conversation after its first question and keeps a title it has', () => {
  const answer = { createdAt: '2026-12-09T10:00:00Z' };
  const fresh = afterAnswer({ id: 'a', title: null }, 'q'.repeat(150), answer);
  assert.equal(fresh.title, 'q'.repeat(100));
  assert.equal(fresh.updatedAt, answer.createdAt);
  assert.equal(afterAnswer({ id: 'a', title: 'First' }, 'Second', answer).title, 'First');
});
