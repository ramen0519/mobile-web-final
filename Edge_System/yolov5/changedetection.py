import os
import cv2
import time
import pathlib
import requests
from datetime import datetime

class ChangeDetection:
    result_prev = []
    HOST = os.environ.get('BLOG_HOST', 'http://127.0.0.1:8000') # 서버 주소 (환경변수)
    username = os.environ.get('BLOG_USERNAME', 'admin') # 계정 (환경변수)
    password = os.environ.get('BLOG_PASSWORD', '')
    student_id = '3910' # 학번 뒤 4자리
    token = ''
    title = ''
    text = ''

    # F1: 이름 대신 박스 위치로 새 재료 확정
    wait_sec = 3.0 # 시작하고 이 시간 동안 보이는 박스는 원래 있던 물건
    stable_sec = 2.0 # 같은 자리에 이 시간 동안 보이면 재료로 확정
    miss_sec = 1.0 # 이 시간 안에 다시 보이면 계속 있던 것으로 봄
    forget_sec = 3.0 # 확정된 재료가 이 시간 동안 안 보이면 치운 것으로 봄
    same_hist = 0.85 # 색 분포가 이만큼 닮으면 이미 보낸 재료로 봄
    skip_names = ['person', 'chair', 'couch', 'bed', 'dining table', 'toilet',
                  'tv', 'microwave', 'oven', 'sink', 'refrigerator'] # 재료가 아닌 큰 물건

    def __init__(self, names):
        self.result_prev = [0 for i in range(len(names))]
        self.start_time = time.time()
        self.background = [] # 원래 있던 박스
        self.candidates = [] # 확정 전 박스
        self.items = [] # 확정된 재료
        self.sent_hists = [] # 보낸 재료의 색 분포

        res = requests.post(self.HOST + '/api-token-auth/', {
            'username': self.username,
            'password': self.password,
        })
        res.raise_for_status()
        self.token = res.json()['token'] #토큰 저장
        print('토큰 발급 완료')

    def add(self, names, detected_current, save_dir, image, det, image_raw):
        now = time.time()
        boxes = []
        for *xyxy, conf, cls in det.tolist():
            if names[int(cls)] not in self.skip_names:
                boxes.append([xyxy, int(cls)])

        # 처음 wait_sec 동안은 배경으로 저장만 함
        if now - self.start_time < self.wait_sec:
            for box, cls in boxes:
                if self.find(self.background, box) is None:
                    self.background.append({'box': box})
            return

        for box, cls in boxes:
            if self.find(self.background, box) is not None:
                continue
            item = self.find(self.items, box)
            if item is not None: # 이미 등록한 재료
                item['last'] = now
                continue
            cand = self.find(self.candidates, box)
            if cand is None:
                self.candidates.append({'box': box, 'last_box': box, 'cls': cls, 'first': now, 'last': now})
            else:
                cand['last_box'] = box
                cand['cls'] = cls
                cand['last'] = now

        # 오래 안 보인 박스는 지움
        self.candidates = [c for c in self.candidates if now - c['last'] <= self.miss_sec]
        self.items = [c for c in self.items if now - c['last'] <= self.forget_sec]

        # 같은 자리에 stable_sec 동안 보인 박스를 재료로 확정
        for cand in sorted(self.candidates, key=lambda c: c['first']):
            if cand['last'] - cand['first'] < self.stable_sec:
                continue
            self.candidates.remove(cand)
            part = self.is_part(cand)
            self.items.append({'box': cand['last_box'], 'confirm': now, 'last': now})
            if part: # 재료의 일부는 보내지 않고 기억만 함
                continue
            hist = self.color_hist(image_raw, cand['last_box'])
            if self.is_sent(hist): # 치웠다가 다시 놓은 재료
                print('이미 보낸 재료 :', names[cand['cls']])
                continue
            self.sent_hists.append(hist)
            self.title = names[cand['cls']]
            self.text = names[cand['cls']] + ", "
            print('새 재료 확정 :', self.text + self.student_id) # 터미널에도 학번 뒤 4자리
            self.send(save_dir, image_raw, cand['last_box'])

    # 반 넘게 겹치는 박스가 있으면 같은 자리로 봄
    def find(self, boxes, box):
        for b in boxes:
            if self.iou(b['box'], box) > 0.5:
                return b
        return None

    # 확정된 재료 박스 안에서 같이 생긴 박스 (병 위에 생기는 작은 박스 등)
    def is_part(self, cand):
        for item in self.items:
            if self.inside(cand['last_box'], item['box']) > 0.7 and cand['first'] <= item['confirm']:
                return True
        return False

    def overlap(self, a, b):
        w = min(a[2], b[2]) - max(a[0], b[0])
        h = min(a[3], b[3]) - max(a[1], b[1])
        if w <= 0 or h <= 0:
            return 0
        return w * h

    def iou(self, a, b):
        inter = self.overlap(a, b)
        area_a = (a[2] - a[0]) * (a[3] - a[1])
        area_b = (b[2] - b[0]) * (b[3] - b[1])
        return inter / (area_a + area_b - inter)

    # a가 b 안에 들어간 비율
    def inside(self, a, b):
        area_a = (a[2] - a[0]) * (a[3] - a[1])
        return self.overlap(a, b) / area_a

    # 박스 안의 색 분포 (밝기는 빼고 색상, 채도만)
    def color_hist(self, image, box):
        x1, y1, x2, y2 = box
        hsv = cv2.cvtColor(image[max(0, int(y1)):int(y2), max(0, int(x1)):int(x2)], cv2.COLOR_BGR2HSV)
        hist = cv2.calcHist([hsv], [0, 1], None, [30, 32], [0, 180, 0, 256])
        cv2.normalize(hist, hist)
        return hist

    # 보낸 재료 중에 색 분포가 닮은 것이 있으면 True
    def is_sent(self, hist):
        for sent in self.sent_hists:
            if cv2.compareHist(sent, hist, cv2.HISTCMP_CORREL) > self.same_hist:
                return True
        return False

    def send(self, save_dir, image, box):
        now = datetime.now()
        now.isoformat()

        today = datetime.now()
        save_path = os.getcwd() / save_dir / 'detected' / str(today.year) / str(today.month) / str(today.day)
        pathlib.Path(save_path).mkdir(parents=True, exist_ok=True)

        full_path = save_path / '{0}-{1}-{2}-{3}.jpg'.format(today.hour,today.minute,today.second,today.microsecond)

        # 원본 화질로 재료만 자름 (여백 10%)
        x1, y1, x2, y2 = box
        mx = (x2 - x1) * 0.1
        my = (y2 - y1) * 0.1
        h, w = image.shape[:2]
        x1, y1 = max(0, int(x1 - mx)), max(0, int(y1 - my))
        x2, y2 = min(w, int(x2 + mx)), min(h, int(y2 + my))
        dst = image[y1:y2, x1:x2]
        cv2.imwrite(full_path, dst)

        # 인증이 필요한 요청에 아래의 headers를 붙임
        headers = {'Authorization' : 'Token ' + self.token, 'Accept' : 'application/json'}

        # Post Create
        data = {
            'title' : self.title,
            'text' : self.text + self.student_id,
            'created_date' : now,
            'published_date' : now
        }
        file = {'image' : open(full_path, 'rb')}
        res = requests.post(self.HOST + '/api_root/Post/', data=data, files=file, headers=headers)
        print(res)
