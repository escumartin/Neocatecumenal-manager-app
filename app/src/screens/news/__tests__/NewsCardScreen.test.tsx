import { fireEvent, render, screen } from '@testing-library/react-native';
import { NewsCard } from '../news-card';
import { communityNews, markupNews, parishNews } from '../support/test-support';
import { newsText } from '@/i18n/es/news';
import { formatNewsMoment } from '@/lib/news/format-date';
import { fontSizeOf, minHeightOf } from '@/screens/bookings/support/layout-checks';

describe('news card', () => {
  it('shows the title, the date, the author and the excerpt', async () => {
    await render(<NewsCard news={parishNews} />);

    expect(screen.getByText(parishNews.title)).toBeOnTheScreen();
    expect(screen.getByText(formatNewsMoment(parishNews.publishedAt))).toBeOnTheScreen();
    expect(screen.getByText(newsText.author.parish)).toBeOnTheScreen();
    expect(screen.getByText(parishNews.excerpt)).toBeOnTheScreen();
  });

  it('names a community by its number', async () => {
    await render(<NewsCard news={communityNews} />);

    expect(screen.getByText(newsText.author.communityNumber(3))).toBeOnTheScreen();
  });

  it('says the item was edited with text', async () => {
    await render(<NewsCard news={communityNews} />);

    expect(screen.getByText(newsText.card.edited)).toBeOnTheScreen();
  });

  it('does not say edited for an item that was never edited', async () => {
    await render(<NewsCard news={parishNews} />);

    expect(screen.queryByText(newsText.card.edited)).not.toBeOnTheScreen();
  });

  it('opens the item that is pressed', async () => {
    const onPress = jest.fn();
    await render(<NewsCard news={parishNews} onPress={onPress} />);

    await fireEvent.press(screen.getByRole('button', { name: /Misa de fin de curso/ }));

    expect(onPress).toHaveBeenCalledWith(parishNews.id);
  });

  it('labels the row with the title, author, date and excerpt for a screen reader', async () => {
    await render(<NewsCard news={communityNews} onPress={jest.fn()} />);

    const label = screen.getByTestId('list-row').props.accessibilityLabel;

    expect(label).toContain(communityNews.title);
    expect(label).toContain(newsText.author.communityNumber(3));
    expect(label).toContain(formatNewsMoment(communityNews.publishedAt));
    expect(label).toContain(newsText.card.edited);
    expect(label).toContain(communityNews.excerpt);
  });

  it('shows markup characters literally', async () => {
    await render(<NewsCard news={markupNews} />);

    expect(screen.getByText('<script>alert(1)</script>')).toBeOnTheScreen();
    expect(screen.getByText(markupNews.excerpt)).toBeOnTheScreen();
  });

  it('keeps every text at 18 points or more and the row at 48 points or more', async () => {
    await render(<NewsCard news={communityNews} onPress={jest.fn()} />);

    for (const text of screen.getAllByText(/\S/)) {
      expect(fontSizeOf(text)).toBeGreaterThanOrEqual(18);
    }
    expect(minHeightOf(screen.getByTestId('list-row'))).toBeGreaterThanOrEqual(48);
  });
});
