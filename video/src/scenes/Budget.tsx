import {Easing, Interactive, interpolate, useCurrentFrame, useVideoConfig} from 'remotion';

// Chart bars are one template, generated from data on purpose.
const categories = [
  {name: 'Alimentação', value: 820, color: '#7ee2a8'},
  {name: 'Transporte', value: 410, color: '#60a5fa'},
  {name: 'Lazer', value: 290, color: '#f472b6'},
  {name: 'Casa', value: 560, color: '#fbbf24'},
];

const Bar = ({index, name, value, color}: {index: number; name: string; value: number; color: string}) => {
  const frame = useCurrentFrame();
  const {fps} = useVideoConfig();
  const start = 0.6 * fps + index * 6;
  const p = interpolate(frame, [start, start + fps], [0, 1], {
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
    easing: Easing.bezier(0.16, 1, 0.3, 1),
  });
  return (
    <div style={{marginBottom: 44}}>
      <div style={{display: 'flex', justifyContent: 'space-between', fontSize: 44, fontWeight: 600, color: '#e5e7eb'}}>
        <span>{name}</span>
        <span>R$ {Math.round(value * p)}</span>
      </div>
      <div style={{marginTop: 14, height: 36, borderRadius: 18, backgroundColor: '#1f2937'}}>
        <div style={{height: '100%', width: `${(value / 900) * 100 * p}%`, borderRadius: 18, backgroundColor: color}} />
      </div>
    </div>
  );
};

const BudgetInner = () => {
  const frame = useCurrentFrame();
  const {fps} = useVideoConfig();

  return (
    <>
      <Interactive.Div
        name="Título"
        style={{
          fontSize: 96,
          fontWeight: 800,
          color: '#ffffff',
          marginBottom: 24,
          opacity: interpolate(frame, [0, 0.5 * fps], [0, 1], {
            extrapolateLeft: 'clamp',
            extrapolateRight: 'clamp',
          }),
        }}
      >
        Seu mês, claro.
      </Interactive.Div>
      <Interactive.Div
        name="Orçamento"
        style={{
          fontSize: 48,
          color: '#9ca3af',
          marginBottom: 80,
          opacity: interpolate(frame, [0.3 * fps, 0.8 * fps], [0, 1], {
            extrapolateLeft: 'clamp',
            extrapolateRight: 'clamp',
          }),
        }}
      >
        R$ 2.080 de R$ 3.000 do orçamento
      </Interactive.Div>
      <div style={{width: 900}}>
        {categories.map((c, i) => (
          <Bar key={c.name} index={i} {...c} />
        ))}
      </div>
    </>
  );
};

export const Budget = Interactive.create({
  Component: BudgetInner,
  layout: 'absolute-fill',
  schema: {...Interactive.backgroundSchema},
});
