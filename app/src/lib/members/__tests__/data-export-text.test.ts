import { membersText } from '@/i18n/es/members';
import { dataExportText } from '../data-export-text';
import { memberUsedDraws } from '@/screens/groups/support/test-support';
import { ana, exportOf, married } from '@/screens/members/support/test-support';

function copyOf(member: Parameters<typeof exportOf>[0]) {
  return { ...exportOf(member), usedDraws: memberUsedDraws };
}

describe('data export text', () => {
  it('ends with the contact data notice, its title and every paragraph', () => {
    const text = dataExportText(copyOf(ana));

    expect(text).toContain(membersText.contact.notice.title);
    for (const paragraph of membersText.contact.notice.paragraphs) {
      expect(text).toContain(paragraph);
    }
  });

  it('names the member, the community and the date of the copy', () => {
    const text = dataExportText(copyOf(ana));

    expect(text).toContain('Copia de los datos de Ana Pérez');
    expect(text).toContain('Comunidad: 12');
    expect(text).toContain('Fecha de la copia: 25/11/2026');
  });

  it('lists every stored contact value and marks the ones not shared', () => {
    const text = dataExportText(copyOf({ ...ana, email: 'ana@example.org' }));

    expect(text).toContain('Móvil: 600000001');
    expect(text).toContain('Fijo: no compartido');
    expect(text).toContain('Correo: ana@example.org');
  });

  it('writes each consent record with decision, channel, date and author', () => {
    const text = dataExportText(copyOf(ana));

    expect(text).toContain('Móvil: concedido, de palabra, 20/11/2026, anotado por Marcos (moderador)');
  });

  it('says deleted user when the author no longer exists', () => {
    const text = dataExportText(copyOf(ana));

    expect(text).toContain('Correo: concedido, por escrito, 21/11/2026, anotado por usuario eliminado (administrador)');
  });

  it('says the member did it from the app and never prints a name for them', () => {
    const text = dataExportText(copyOf(ana));

    expect(text).toContain('Correo: retirado, desde la aplicación, 22/11/2026, anotado por el propio hermano');
  });

  it('says there are no consent records when there are none', () => {
    const text = dataExportText({ ...copyOf(ana), consentRecords: [] });

    expect(text).toContain('Sin registro de consentimientos.');
  });

  it('names the spouse of a married member', () => {
    expect(dataExportText(copyOf(married))).toContain('Matrimonio: con Luis Álvarez');
  });

  it('says no marriage is registered for a member without marriage', () => {
    expect(dataExportText(copyOf(ana))).toContain('Sin matrimonio registrado');
  });

  it('lists the used draws newest first with date, group number and companions', () => {
    const text = dataExportText(copyOf(ana));

    expect(text).toContain('Repartos en grupos en los que figura:');
    expect(text).toContain('- 30/11/2026: grupo 2, con Marta, Luis Álvarez');
    expect(text).toContain('- 02/11/2026: grupo 1, sin compañeros');
    expect(text.indexOf('30/11/2026')).toBeLessThan(text.indexOf('02/11/2026'));
  });

  it('says there are no draws when there are none', () => {
    const text = dataExportText({ ...copyOf(ana), usedDraws: [] });

    expect(text).toContain('Sin repartos en grupos.');
  });

  it('never prints ids of members or draws', () => {
    expect(dataExportText(copyOf(married))).not.toContain(married.spouse?.id ?? 'no-id');
  });
});
