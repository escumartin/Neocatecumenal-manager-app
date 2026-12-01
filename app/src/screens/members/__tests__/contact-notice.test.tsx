import { screen } from '@testing-library/react-native';
import { ContactNotice } from '../contact-notice';
import { membersText } from '@/i18n/es/members';
import { renderAs } from '@/screens/communities/support/test-support';

describe('data notice', () => {
  it('is titled as a notice about the data in the community', async () => {
    await renderAs('MODERATOR', <ContactNotice />);

    expect(screen.getByRole('heading', { name: 'Aviso sobre tus datos en la comunidad' })).toBeOnTheScreen();
    expect(membersText.contact.notice.title).toBe('Aviso sobre tus datos en la comunidad');
  });

  it('informs about the marriage: what, what for, who sees it, how long and the legal basis', () => {
    const paragraph = membersText.contact.notice.paragraphs.find((text) => text.startsWith('Matrimonio'));

    expect(paragraph).toBeDefined();
    expect(paragraph).toMatch(/se guarda/i);
    expect(paragraph).toMatch(/para no separaros|para no separar/i);
    expect(paragraph).toMatch(/moderador/i);
    expect(paragraph).toMatch(/se conserva/i);
    expect(paragraph).toContain('art. 9.2.d');
  });

  it('informs about the used draws: what, what for, who sees them, how long and the legal basis', () => {
    const paragraph = membersText.contact.notice.paragraphs.find((text) => text.startsWith('Repartos'));

    expect(paragraph).toBeDefined();
    expect(paragraph).toMatch(/se guarda/i);
    expect(paragraph).toMatch(/no repetir/i);
    expect(paragraph).toMatch(/moderador/i);
    expect(paragraph).toMatch(/se conserva/i);
    expect(paragraph).toMatch(/60/);
    expect(paragraph).toContain('art. 9.2.d');
  });

  it('shows every paragraph', async () => {
    await renderAs('MODERATOR', <ContactNotice />);

    for (const paragraph of membersText.contact.notice.paragraphs) {
      expect(screen.getByText(paragraph)).toBeOnTheScreen();
    }
  });
});
