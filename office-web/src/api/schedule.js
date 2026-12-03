import request from './request'

/** 日历查询：GET /api/schedule/calendar?viewType=&startDate=&endDate= */
export function getCalendar(params) {
  return request.get('/schedule/calendar', { params })
}

export function getSchedule(id) {
  return request.get(`/schedule/${id}`)
}

export function createSchedule(data) {
  return request.post('/schedule/create', data)
}

export function updateSchedule(data) {
  return request.put('/schedule/update', data)
}

export function deleteSchedule(id) {
  return request.delete('/schedule/delete', { params: { id } })
}

/** 更新本人参与状态：PUT /api/schedule/{id}/attendance */
export function updateAttendance(id, attendanceStatus) {
  return request.put(`/schedule/${id}/attendance`, { attendanceStatus })
}
