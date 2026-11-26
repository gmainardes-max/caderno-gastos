import {Easing, Interactive, interpolate, useCurrentFrame, useVideoConfig} from 'remotion';

const HookInner = () => {
  const frame = useCurrentFrame();
  const {fps} = useVideoConfig();

  return (
    <>
      <Interactive.Div
        name="Pergunta"
        style={{
          fontSize: 120,
          fontWeight: 800,
          lineHeight: 1.05,
          color: '#ffffff',
          textAlign: 'center',
          padding: '0 100px',
          opacity: interpolate(frame, [0, 0.6 * fps], [0, 1], {
            extrapolateLeft: 'clamp',
            extrapolateRight: 'clamp',
          }),
          translate: interpolate(frame, [0, 0.8 * fps], ['0px 80px', '0px 0px'], {
            extrapolateLeft: 'clamp',
            extrapolateRight: 'clamp',
            easing: Easing.bezier(0.16, 1, 0.3, 1),
          }),
        }}
      >
        Pra onde foi o seu dinheiro?
      </Interactive.Div>
      <Interactive.Div
        name="Subtítulo"
        style={{
          marginTop: 60,
          fontSize: 52,
          fontWeight: 600,
          color: '#7ee2a8',
          textAlign: 'center',
          opacity: interpolate(frame, [1 * fps, 1.6 * fps], [0, 1], {
            extrapolateLeft: 'clamp',
            extrapolateRight: 'clamp',
          }),
        }}
      >
        Deixa que o app anota.
      </Interactive.Div>
    </>
  );
};

export const Hook = Interactive.create({
  Component: HookInner,
  layout: 'absolute-fill',
  schema: {...Interactive.backgroundSchema},
});
