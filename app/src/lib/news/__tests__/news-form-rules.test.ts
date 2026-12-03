import { newsText } from '@/i18n/es/news';
import { newsFailureProblem, toPublishInput, toUpdateInput, validateNewsForm } from '../news-form-rules';

const COMMUNITY_ID = '6f1c1f1e-0000-4000-8000-000000000012';

describe('validating the news form', () => {
  it('accepts a title and a body', () => {
    expect(validateNewsForm({ title: 'Misa', body: 'Hoy a las 20:00' })).toBeNull();
  });

  it.each(['', '   ', '\t \n'])('asks for the title when it is %j', (title) => {
    expect(validateNewsForm({ title, body: 'Texto' })).toEqual({ field: 'title', code: 'REQUIRED' });
  });

  it.each(['', '   ', '\n\n  \n'])('asks for the body when it is %j', (body) => {
    expect(validateNewsForm({ title: 'Misa', body })).toEqual({ field: 'body', code: 'REQUIRED' });
  });

  it('accepts a title of 120 characters and rejects one of 121', () => {
    expect(validateNewsForm({ title: 'a'.repeat(120), body: 'Texto' })).toBeNull();
    expect(validateNewsForm({ title: 'a'.repeat(121), body: 'Texto' })).toEqual({ field: 'title', code: 'TOO_LONG' });
  });

  it('accepts a body of 4000 characters and rejects one of 4001', () => {
    expect(validateNewsForm({ title: 'Misa', body: 'a'.repeat(4000) })).toBeNull();
    expect(validateNewsForm({ title: 'Misa', body: 'a'.repeat(4001) })).toEqual({ field: 'body', code: 'TOO_LONG' });
  });

  it('measures the limits after trimming', () => {
    expect(validateNewsForm({ title: `  ${'a'.repeat(120)}  `, body: `\n${'a'.repeat(4000)}\n` })).toBeNull();
  });

  it('counts an emoji as one character', () => {
    expect(validateNewsForm({ title: '😀'.repeat(120), body: '😀'.repeat(4000) })).toBeNull();
    expect(validateNewsForm({ title: '😀'.repeat(121), body: 'Texto' })).toEqual({ field: 'title', code: 'TOO_LONG' });
  });

  it('reports the title before the body', () => {
    expect(validateNewsForm({ title: '', body: '' })).toEqual({ field: 'title', code: 'REQUIRED' });
  });

  it('accepts markup characters as plain text', () => {
    expect(validateNewsForm({ title: '<script>alert(1)</script>', body: '**negrita** [x](javascript:alert(1))' })).toBeNull();
  });
});

describe('building the news request', () => {
  it('trims the texts, composes accents and unifies line breaks', () => {
    expect(toPublishInput({ title: '  Café  ', body: ' uno\r\ndos\rtres ' })).toEqual({
      title: 'Café',
      body: 'uno\ndos\ntres',
    });
  });

  it('sends no author when none is chosen', () => {
    expect(toPublishInput({ title: 'Misa', body: 'Texto' })).not.toHaveProperty('authorKind');
    expect(toPublishInput({ title: 'Misa', body: 'Texto' })).not.toHaveProperty('communityId');
  });

  it('publishes as the parish', () => {
    expect(toPublishInput({ title: 'Misa', body: 'Texto', author: 'PARISH' })).toEqual({
      title: 'Misa',
      body: 'Texto',
      authorKind: 'PARISH',
    });
  });

  it('publishes as a community', () => {
    expect(toPublishInput({ title: 'Misa', body: 'Texto', author: COMMUNITY_ID })).toEqual({
      title: 'Misa',
      body: 'Texto',
      authorKind: 'COMMUNITY',
      communityId: COMMUNITY_ID,
    });
  });

  it('sends the version read with the cleaned texts when editing', () => {
    expect(toUpdateInput({ title: ' Misa ', body: ' Texto ' }, 4)).toEqual({ version: 4, title: 'Misa', body: 'Texto' });
  });
});

describe('explaining a failed request', () => {
  it.each([
    ['title', 'REQUIRED', newsText.form.fieldErrors.TITLE_REQUIRED],
    ['title', 'TOO_LONG', newsText.form.fieldErrors.TITLE_TOO_LONG],
    ['title', 'INVALID_FORMAT', newsText.form.fieldErrors.TITLE_INVALID],
    ['body', 'REQUIRED', newsText.form.fieldErrors.BODY_REQUIRED],
    ['body', 'TOO_LONG', newsText.form.fieldErrors.BODY_TOO_LONG],
    ['body', 'INVALID_FORMAT', newsText.form.fieldErrors.BODY_INVALID],
  ] as const)('maps a 422 on %s with %s to its own message', (field, code, message) => {
    expect(
      newsFailureProblem({ status: 422, code: 'VALIDATION_FAILED', fieldErrors: [{ field, code }] }),
    ).toEqual({ field, message });
  });

  it.each(['COMMUNITY_REQUIRED', 'COMMUNITY_NOT_FOUND', 'COMMUNITY_DEACTIVATED', 'FIELD_NOT_ALLOWED'])(
    'maps %s to the author choice',
    (code) => {
      expect(newsFailureProblem({ status: 422, code })).toEqual({
        field: 'author',
        message: newsText.form.fieldErrors[code],
      });
    },
  );

  it('maps a concurrent modification to a general message', () => {
    expect(newsFailureProblem({ status: 409, code: 'CONCURRENT_MODIFICATION' })).toEqual({
      field: null,
      message: newsText.errors.CONCURRENT_MODIFICATION,
    });
  });

  it('maps a missing news item to a general message', () => {
    expect(newsFailureProblem({ status: 404, code: 'NOT_FOUND' })).toEqual({
      field: null,
      message: newsText.errors.NOT_FOUND,
    });
  });

  it('maps a forbidden request to a general message', () => {
    expect(newsFailureProblem({ status: 403, code: 'FORBIDDEN' })).toEqual({
      field: null,
      message: newsText.errors.FORBIDDEN,
    });
  });

  it('falls back to a generic message for anything else', () => {
    expect(newsFailureProblem({ status: 500 })).toEqual({ field: null, message: newsText.errors.UNKNOWN });
  });
});
