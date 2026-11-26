import {Easing, Interactive, interpolate, useCurrentFrame, useVideoConfig} from 'remotion';

type Props = {
  readonly label: string;
  readonly sender: string;
  readonly message: string;
  readonly store: string;
  readonly category: string;
  readonly amount: string;
  readonly amountColor: string;
};

const CaptureInner = ({label, sender, message, store, category, amount, amountColor}: Props) => {
  const frame = useCurrentFrame();
  const {fps} = useVideoConfig();

  return (
    <>
      <Interactive.Div
        name="Rótulo"
        style={{
          position: 'absolute',
          top: 220,
          fontSize: 84,
          fontWeight: 800,
          color: '#ffffff',
          opacity: interpolate(frame, [0, 0.5 * fps], [0, 1], {
            extrapolateLeft: 'clamp',
            extrapolateRight: 'clamp',
          }),
        }}
      >
        {label}
      </Interactive.Div>
      <Interactive.Div
        name="Notificação"
        style={{
          width: 900,
          borderRadius: 40,
          padding: 48,
          boxSizing: 'border-box',
          backgroundColor: '#1f2937',
          color: '#e5e7eb',
          translate: interpolate(frame, [0.2 * fps, 0.9 * fps], ['0px -900px', '0px -180px'], {
            extrapolateLeft: 'clamp',
            extrapolateRight: 'clamp',
            easing: Easing.bezier(0.16, 1, 0.3, 1),
          }),
        }}
      >
        <div style={{fontSize: 36, fontWeight: 600, color: '#9ca3af'}}>{sender} · agora</div>
        <div style={{fontSize: 44, marginTop: 20, lineHeight: 1.3}}>{message}</div>
      </Interactive.Div>
      <Interactive.Div
        name="Seta"
        style={{
          position: 'absolute',
          fontSize: 100,
          color: '#7ee2a8',
          translate: '0px 80px',
          opacity: interpolate(frame, [1.2 * fps, 1.5 * fps], [0, 1], {
            extrapolateLeft: 'clamp',
            extrapolateRight: 'clamp',
          }),
        }}
      >
        ↓
      </Interactive.Div>
      <Interactive.Div
        name="Lançamento"
        style={{
          width: 900,
          borderRadius: 40,
          padding: 48,
          boxSizing: 'border-box',
          position: 'absolute',
          backgroundColor: '#ffffff',
          color: '#111827',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          translate: '0px 360px',
          opacity: interpolate(frame, [1.5 * fps, 1.9 * fps], [0, 1], {
            extrapolateLeft: 'clamp',
            extrapolateRight: 'clamp',
          }),
          scale: interpolate(frame, [1.5 * fps, 2.1 * fps], [0.8, 1], {
            extrapolateLeft: 'clamp',
            extrapolateRight: 'clamp',
            easing: Easing.spring({damping: 12}),
            output: 'perceptual-scale',
          }),
        }}
      >
        <div>
          <div style={{fontSize: 56, fontWeight: 800}}>{store}</div>
          <div
            style={{
              display: 'inline-block',
              marginTop: 16,
              fontSize: 36,
              fontWeight: 600,
              padding: '8px 24px',
              borderRadius: 999,
              backgroundColor: '#dcfce7',
              color: '#166534',
            }}
          >
            {category}
          </div>
        </div>
        <div style={{fontSize: 60, fontWeight: 800, color: amountColor}}>{amount}</div>
      </Interactive.Div>
    </>
  );
};

export const Capture = Interactive.create({
  Component: CaptureInner,
  layout: 'absolute-fill',
  schema: {
    ...Interactive.backgroundSchema,
    label: {type: 'string', default: '', description: 'Rótulo'},
    sender: {type: 'string', default: '', description: 'Remetente'},
    message: {type: 'string', default: '', description: 'Mensagem'},
    store: {type: 'string', default: '', description: 'Loja'},
    category: {type: 'string', default: '', description: 'Categoria'},
    amount: {type: 'string', default: '', description: 'Valor'},
    amountColor: {type: 'color', default: '#111827', description: 'Cor do valor'},
  },
});
