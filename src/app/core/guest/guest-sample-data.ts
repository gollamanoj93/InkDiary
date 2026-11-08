import { addDays, DateKey, toKey } from '../date-utils';
import { Contact, Reminder, CalendarAlert, TodoRef } from '../models';
import type { GuestEntry, GuestState } from './guest-repository';

const newId = () => crypto.randomUUID();

/** The same example entries a new account gets, placed around today, for people trying Inkfold without an account. */
export function guestSampleState(today: Date): GuestState {
  const day = (offset: number): DateKey => toKey(addDays(today, offset));
  const entries: Record<DateKey, GuestEntry> = {};
  const entry = (date: DateKey) => (entries[date] ??= { todos: [], activities: [], memories: [] });

  const todo = (date: DateKey, text: string, done = false, reminder: Reminder | null = null, alert: CalendarAlert | null = null) =>
    entry(date).todos.push({ id: newId(), entryDate: date, text, done, reminder, alert } satisfies TodoRef);
  const activity = (date: DateKey, time: string, text: string, category: string) =>
    entry(date).activities.push({ id: newId(), entryDate: date, time, text, category });
  const memory = (date: DateKey, text: string, mood: string, pinned = false) =>
    entry(date).memories.push({ id: newId(), entryDate: date, text, mood, pinned });

  const d0 = day(0);
  todo(d0, 'Send revised quote to Lakshmi at Arka Interiors', false, { time: '11:00', repeat: 'none' });
  todo(d0, 'Book car service for Saturday', false, null, { date: day(3), time: '09:00', before: '1d' });
  todo(d0, 'Call Amma after dinner', false, { time: '20:30', repeat: 'daily' });
  todo(d0, 'Pay electricity bill', true);
  activity(d0, '07:00', 'Morning walk around the lake, 5.2 km', 'Health');
  activity(d0, '09:30', 'Stand-up with the design team', 'Work');
  activity(d0, '13:00', 'Lunch with Ravi', 'Family');
  activity(d0, '18:15', 'Guitar practice, worked on the barre chords', 'Leisure');
  memory(d0, 'Ravi told us his startup got funded. He teared up describing the first pitch, when only two people turned up.', 'Grateful', true);
  memory(d0, 'First cold morning of the season. Fog sat over the lake until eight.', 'Calm');

  const d2 = day(-2);
  todo(d2, 'Return library books', true);
  todo(d2, 'Order birthday gift for Anu', true);
  activity(d2, '10:00', 'Farmers market with Anu', 'Errands');
  activity(d2, '16:00', 'Started reading a new novel', 'Leisure');
  memory(d2, 'Anu bargained for ten minutes over a pumpkin and then paid full price anyway because she liked the seller.', 'Joyful');

  const d4 = day(-4);
  todo(d4, 'Site visit for home office renovation', true);
  activity(d4, '11:30', 'Met Lakshmi from Arka Interiors at home', 'Errands');

  const d6 = day(-6);
  todo(d6, 'Dental check-up', true);
  activity(d6, '08:45', 'Check-up at Lakeside Dental', 'Health');
  memory(d6, 'No cavities. Dr. Iyer says the night guard is working.', 'Proud');

  const in2 = day(2);
  todo(in2, 'Submit quarterly expense report', false, { time: '10:00', repeat: 'none' }, { date: in2, time: '17:00', before: '1h' });
  todo(in2, 'Pick up dry cleaning');
  todo(day(5), 'Anu’s birthday dinner, table booked for 8', false, { time: '18:00', repeat: 'none' });

  const createdAt = today.toISOString();
  const contacts: Contact[] = [
    {
      id: newId(), createdAt, linkedDate: d0, name: 'Ravi Kumar', company: 'Fernleaf Labs', role: 'Co-founder',
      tags: 'Friend, Work', purpose: 'Catch-up; possible freelance design work', howMet: 'Lunch', reference: 'College friend',
      followUp: day(7), phone: '+91 98450 21734', email: 'ravi@fernleaf.example', address: '4th Cross, Indiranagar, Bengaluru',
      notes: 'Wants a brand refresh before the next round. Follow up with portfolio link.',
    },
    {
      id: newId(), createdAt, linkedDate: d4, name: 'Lakshmi Narayan', company: 'Arka Interiors', role: 'Interior designer',
      tags: 'Home, Vendor', purpose: 'Home office renovation quote', howMet: 'Site visit', reference: 'Ravi Kumar',
      followUp: d0, phone: '+91 99001 55620', email: 'lakshmi@arka.example', address: '12 MG Road, Bengaluru',
      notes: 'Prefers WhatsApp. Quoted 6 weeks for carpentry. Asked for photos of the window wall.',
    },
    {
      id: newId(), createdAt, linkedDate: d6, name: 'Dr. Meera Iyer', company: 'Lakeside Dental', role: 'Dentist',
      tags: 'Health', purpose: 'Six-month check-up', howMet: 'Appointment', reference: '', followUp: '',
      phone: '+91 80 4123 9900', email: '', address: 'Lakeside Clinic, 2nd Floor', notes: 'Next check-up due in April.',
    },
  ];

  return { version: 1, entries, contacts, documents: [], sampleData: true, edited: false };
}
