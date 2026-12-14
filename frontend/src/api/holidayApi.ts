import { requestJson } from './employeeApi';
import type { Holiday, HolidayRequest } from '../types/holiday';

export async function fetchHolidays(year?: number): Promise<Holiday[]> {
  const query = year ? `?year=${year}` : '';
  return requestJson<Holiday[]>(`/holidays${query}`);
}

export async function createHoliday(payload: HolidayRequest): Promise<Holiday> {
  return requestJson<Holiday>('/holidays', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export async function updateHoliday(id: number, payload: HolidayRequest): Promise<Holiday> {
  return requestJson<Holiday>(`/holidays/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
}

export async function deleteHoliday(id: number): Promise<void> {
  return requestJson<void>(`/holidays/${id}`, {
    method: 'DELETE',
  });
}
