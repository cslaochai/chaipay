import request from './request'

export default {
  list: () => request.get('/channels'),
  setStatus: (code, status) => request.patch(`/channels/${code}/status`, { status }),
  toggleCircuit: (code, open) => request.patch(`/channels/${code}/circuit`, { open })
}
