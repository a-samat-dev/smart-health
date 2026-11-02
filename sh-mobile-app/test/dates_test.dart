import 'package:flutter_test/flutter_test.dart';
import 'package:sh_mobile_app/utils/dates.dart';

void main() {
  test('weeks start on Monday', () {
    // Sunday, November 8, 2026.
    expect(startOfWeek(DateTime(2026, 11, 8, 15, 30)), DateTime(2026, 11, 2));
    expect(startOfWeek(DateTime(2026, 11, 2)), DateTime(2026, 11, 2));
  });

  test('adding days keeps the time of day across months', () {
    expect(addDays(DateTime(2026, 10, 30, 9), 3), DateTime(2026, 11, 2, 9));
  });

  test('names days of the week as the API does', () {
    expect(dayOfWeek(DateTime(2026, 11, 2)), 'MONDAY');
    expect(formatDayOfWeek('SATURDAY'), 'Saturday');
  });
}
