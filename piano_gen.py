key_set = [
    "A0",  "A#0", "B0",
    "C1",  "C#1", "D1",  "D#1", "E1",  "F1",  "F#1", "G1",  "G#1",
    "A1",  "A#1", "B1",
    "C2",  "C#2", "D2",  "D#2", "E2",  "F2",  "F#2", "G2",  "G#2",
    "A2",  "A#2", "B2",
    "C3",  "C#3", "D3",  "D#3", "E3",  "F3",  "F#3", "G3",  "G#3",
    "A3",  "A#3", "B3",
    "C4",  "C#4", "D4",  "D#4", "E4",  "F4",  "F#4", "G4",  "G#4",
    "A4",  "A#4", "B4",
    "C5",  "C#5", "D5",  "D#5", "E5",  "F5",  "F#5", "G5",  "G#5",
    "A5",  "A#5", "B5",
    "C6",  "C#6", "D6",  "D#6", "E6",  "F6",  "F#6", "G6",  "G#6",
    "A6",  "A#6", "B6",
    "C7",  "C#7", "D7",  "D#7", "E7",  "F7",  "F#7", "G7",  "G#7",
    "A7",  "A#7", "B7",
    "C8"
]
t=''
def add_tone(time,tn,amp=.7):
	return str(time)+","+tn+",1,"+str(amp)+",2"+'\n'
i=0
while(i <20):
	t=t+add_tone(i,key_set[pow(5,i,11)])
#	t=t+add_tone(i+0.7,key_set[11*1+pow(10,i,11)])
	t=t+add_tone(i+.5 ,key_set[11*5+pow(10,i,11)])
	t=t+add_tone(i+.25 ,key_set[11*2+pow(10,i,11)-1])
#	t=t+add_tone(i+1.5,key_set[11*3+pow(2,i,11)])
#	t=t+add_tone(i+.25,key_set[11*4+pow(10,i,11)])
#	t=t+add_tone(i+0.75,key_set[11*5+pow(3,i,11)])
#	t=t+add_tone(i+1.25,key_set[11*6+pow(10,i,11)])
#	t=t+add_tone(i+1.75,key_set[11*7+pow(2,i,11)])
#	t=t+add_tone(i+1.75,key_set[11*8+pow(10,i,11)])

#	t=t+add_tone(t,key_set[11*4+1])
#	t=t+add_tone(t,key_set[11*5+1])
#	t=t+add_tone(t,key_set[11*6+1])
#	t=t+add_tone(t,key_set[11*7+1])
	i=i+1
#t=t+add_tone(0,key_set[1])

print(t)
f=open("/sdcard/t.txt","wb")
f.write(t.encode())
f.close()