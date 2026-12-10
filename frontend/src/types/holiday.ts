export interface Holiday {
  id: number;
  holidayDate: string;
  name: string;
  createdAt: string;
}

export interface HolidayRequest {
  holidayDate: string;
  name: string;
}
