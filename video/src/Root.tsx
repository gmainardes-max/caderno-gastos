import {Composition} from 'remotion';
import {Promo} from './Promo';

// 5 cenas (3 + 3.5 + 3.5 + 3.5 + 3 s = 16.5 s) menos 4 transições de 15 frames
export const RemotionRoot: React.FC = () => {
  return (
    <Composition
      id="Promo"
      component={Promo}
      durationInFrames={435}
      fps={30}
      width={1080}
      height={1920}
    />
  );
};
