import { createDiscreteApi } from 'naive-ui'

const { message, notification } = createDiscreteApi(
  ['message', 'notification'],
  {
    configProviderProps: {},
  },
)

export { message as naiveMessage, notification as naiveNotification }
