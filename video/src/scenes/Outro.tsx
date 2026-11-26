import {Easing, Interactive, interpolate, useCurrentFrame, useVideoConfig} from 'remotion';

const OutroInner = () => {
  const frame = useCurrentFrame();
  const {fps} = useVideoConfig();

  return (
    <>
      <Interactive.Div
        name="Ícone"
        style={{
          width: 220,
          height: 220,
          borderRadius: 56,
          backgroundColor: '#7ee2a8',
          color: '#0b1220',
          fontSize: 140,
          fontWeight: 800,
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'center',
          scale: interpolate(frame, [0, 0.8 * fps], [0, 1], {
            extrapolateLeft: 'clamp',
            extrapolateRight: 'clamp',
            easing: Easing.spring({damping: 10}),
            output: 'perceptual-scale',
          }),
        }}
      >
        R$
      </Interactive.Div>
      <Interactive.Div
        name="Nome do app"
        style={{
          marginTop: 70,
          fontSize: 100,
          fontWeight: 800,
          color: '#ffffff',
          textAlign: 'center',
          opacity: interpolate(frame, [0.4 * fps, 1 * fps], [0, 1], {
            extrapolateLeft: 'clamp',
            extrapolateRight: 'clamp',
          }),
        }}
      >
        Controle Financeiro
      </Interactive.Div>
      <Interactive.Div
        name="Slogan"
        style={{
          marginTop: 36,
          fontSize: 50,
          color: '#9ca3af',
          textAlign: 'center',
          padding: '0 100px',
          opacity: interpolate(frame, [0.9 * fps, 1.5 * fps], [0, 1], {
            extrapolateLeft: 'clamp',
            extrapolateRight: 'clamp',
          }),
        }}
      >
        Seus gastos anotados sozinhos.{'\n'}Dados só no seu celular.
      </Interactive.Div>
    </>
  );
};

export const Outro = Interactive.create({
  Component: OutroInner,
  layout: 'absolute-fill',
  schema: {...Interactive.backgroundSchema},
});
